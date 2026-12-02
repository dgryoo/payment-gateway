package com.ryoo.payment_gateway.settlement.repository;

import com.ryoo.payment_gateway.settlement.domain.Settlement;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.Repository;
import org.springframework.transaction.annotation.Transactional;

public interface SettlementRepository extends Repository<Settlement, UUID> {
  @Modifying
  @Transactional
  @Query(
      value =
          """
          insert into fee_rule(id,merchant_id,rate,effective_from,refund_fee)
          values(:id,:merchant,:rate,:from,:refundFee)
          on conflict do nothing
          """,
      nativeQuery = true)
  int addRule(UUID id, UUID merchant, BigDecimal rate, OffsetDateTime from, boolean refundFee);

  @Modifying
  @Transactional
  @Query(
      value =
          """
          insert into settlement(id,merchant_id,period_start,period_end)
          values(:id,:merchant,:start,:end)
          """,
      nativeQuery = true)
  void open(UUID id, UUID merchant, OffsetDateTime start, OffsetDateTime end);

  @Transactional
  @Query(
      value =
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
            where p.merchant_id=:merchant and e.occurred_at<:end and e.amount_delta<>0
              and not exists(select 1 from settlement_item old where old.event_id=e.event_id)
          ), priced as (
            select *,round(approved*rate) original_fee from candidates
          ), booked as (
            insert into settlement_item(event_id,settlement_id,rule_id,gross,fee)
            select event_id,:id,rule_id,amount_delta,case
              when amount_delta>0 then original_fee when not refund_fee then 0
              else round(original_fee*prior_refund/approved)-round(original_fee*(prior_refund-amount_delta)/approved)
              end from priced where rule_id is not null
          )
          select exists(select 1 from candidates where rule_id is null)
          """,
      nativeQuery = true)
  boolean bookAndCheckMissingRules(UUID merchant, OffsetDateTime end, UUID id);
}
