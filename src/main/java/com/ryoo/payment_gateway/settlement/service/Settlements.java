package com.ryoo.payment_gateway.settlement.service;

import com.ryoo.payment_gateway.api.ApiProblem;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Settlements {
  public record Rule(
      UUID feeRuleId, BigDecimal rate, OffsetDateTime effectiveFrom, boolean refundFee) {}

  public record Summary(
      UUID settlementId,
      OffsetDateTime periodStart,
      OffsetDateTime periodEnd,
      long gross,
      long fee,
      long net) {}

  public record Item(
      UUID eventId, UUID paymentId, UUID ruleId, BigDecimal rate, long gross, long fee) {}

  public record Statement(Summary summary, List<Item> items, UUID nextCursor) {}

  public record Page(List<Summary> items, OffsetDateTime nextCursor) {}

  private static final String SUMMARY =
      """
    select s.id as settlement_id,s.period_start,s.period_end,
      coalesce(sum(i.gross),0) gross,coalesce(sum(i.fee),0) fee,coalesce(sum(i.gross-i.fee),0) net
    from settlement s left join settlement_item i on i.settlement_id=s.id
    """;
  private final JdbcClient db;

  public Settlements(JdbcClient db) {
    this.db = db;
  }

  private void lockMerchant(UUID merchant) {
    db.sql("select id from merchant where id=? for update")
        .param(merchant)
        .query(UUID.class)
        .optional()
        .orElseThrow(() -> new ApiProblem(404, "MERCHANT_NOT_FOUND"));
  }

  @Transactional
  public Rule rule(UUID merchant, BigDecimal rate, OffsetDateTime from, boolean refundFee) {
    lockMerchant(merchant);
    if (db.sql("select exists(select 1 from settlement where merchant_id=? and period_end>?)")
        .params(merchant, from)
        .query(Boolean.class)
        .single()) throw new ApiProblem(409, "PERIOD_ALREADY_CLOSED");
    var rule = new Rule(UUID.randomUUID(), rate, from, refundFee);
    if (db.sql(
                "insert into fee_rule(id,merchant_id,rate,effective_from,refund_fee) values(?,?,?,?,?) on conflict do nothing")
            .params(rule.feeRuleId(), merchant, rate, from, refundFee)
            .update()
        == 0) throw new ApiProblem(409, "FEE_RULE_EXISTS");
    return rule;
  }

  @Transactional
  public Summary close(UUID merchant, OffsetDateTime start, OffsetDateTime end) {
    start = start.truncatedTo(java.time.temporal.ChronoUnit.MICROS);
    end = end.truncatedTo(java.time.temporal.ChronoUnit.MICROS);
    if (!start.isBefore(end) || end.isAfter(OffsetDateTime.now()))
      throw new ApiProblem(400, "INVALID_PERIOD");
    lockMerchant(merchant);
    var existing =
        db.sql("select id from settlement where merchant_id=? and period_start=? and period_end=?")
            .params(merchant, start, end)
            .query(UUID.class)
            .optional();
    if (existing.isPresent()) return summary(merchant, existing.get());
    var previous =
        db.sql(
                "select period_end from settlement where merchant_id=? order by period_end desc limit 1")
            .param(merchant)
            .query(OffsetDateTime.class)
            .optional();
    if (previous.isPresent() && !previous.get().isEqual(start))
      throw new ApiProblem(409, "PERIOD_MUST_BE_CONTIGUOUS");
    if (previous.isEmpty()
        && db.sql(
                """
      select exists(select 1 from payment_event e join payment p on p.id=e.payment_id
      where p.merchant_id=? and e.amount_delta<>0 and e.occurred_at<?)
      """)
            .params(merchant, start)
            .query(Boolean.class)
            .single()) throw new ApiProblem(409, "EARLIER_UNSETTLED_EVENTS");
    UUID id = UUID.randomUUID();
    db.sql("insert into settlement(id,merchant_id,period_start,period_end) values(?,?,?,?)")
        .params(id, merchant, start, end)
        .update();
    boolean missing =
        db.sql(
                """
      with candidates as (
        select e.*,p.amount approved,r.id rule_id,r.rate,r.refund_fee,
          coalesce((select -sum(h.amount_delta) from payment_event h where h.payment_id=e.payment_id
              and h.sequence<e.sequence and h.amount_delta<0),0) prior_refund
        from payment_event e join payment p on p.id=e.payment_id
        join payment_event approval on approval.payment_id=p.id and approval.status='APPROVED'
        left join lateral (
          select f.* from fee_rule f where f.merchant_id=p.merchant_id and f.effective_from<=approval.occurred_at
          order by f.effective_from desc limit 1
        ) r on true
        where p.merchant_id=? and e.occurred_at<? and e.amount_delta<>0
          and not exists(select 1 from settlement_item old where old.event_id=e.event_id)
      ), priced as (
        select *,round(approved*rate) original_fee from candidates
      ), booked as (
        insert into settlement_item(event_id,settlement_id,rule_id,gross,fee)
        select event_id,?,rule_id,amount_delta,case
          when amount_delta>0 then original_fee when not refund_fee then 0
          else round(original_fee*prior_refund/approved)-round(original_fee*(prior_refund-amount_delta)/approved)
          end from priced where rule_id is not null
      )
      select exists(select 1 from candidates where rule_id is null)
      """)
            .params(merchant, end, id)
            .query(Boolean.class)
            .single();
    if (missing) throw new ApiProblem(409, "MISSING_FEE_RULE");
    return summary(merchant, id);
  }

  public Summary summary(UUID merchant, UUID id) {
    return db.sql(SUMMARY + " where s.merchant_id=? and s.id=? group by s.id")
        .params(merchant, id)
        .query(Summary.class)
        .optional()
        .orElseThrow(() -> new ApiProblem(404, "SETTLEMENT_NOT_FOUND"));
  }

  public Page list(UUID merchant, OffsetDateTime before, int limit) {
    var rows =
        db.sql(
                SUMMARY
                    + " where s.merchant_id=? and (cast(? as timestamptz) is null or s.period_end<?) group by s.id order by s.period_end desc limit ?")
            .param(1, merchant)
            .param(2, before)
            .param(3, before)
            .param(4, limit + 1)
            .query(Summary.class)
            .list();
    return rows.size() > limit
        ? new Page(rows.subList(0, limit), rows.get(limit - 1).periodEnd())
        : new Page(rows, null);
  }

  public Statement detail(UUID merchant, UUID id, UUID after, int limit) {
    Summary header = summary(merchant, id);
    var items =
        db.sql(
                """
      select i.event_id,e.payment_id,i.rule_id,f.rate,i.gross,i.fee from settlement_item i
      join fee_rule f on f.id=i.rule_id join payment_event e using(event_id)
      where i.settlement_id=? and (cast(? as uuid) is null or i.event_id>?) order by i.event_id limit ?
      """)
            .param(1, id)
            .param(2, after)
            .param(3, after)
            .param(4, limit + 1)
            .query(Item.class)
            .list();
    return items.size() > limit
        ? new Statement(header, items.subList(0, limit), items.get(limit - 1).eventId())
        : new Statement(header, items, null);
  }
}
