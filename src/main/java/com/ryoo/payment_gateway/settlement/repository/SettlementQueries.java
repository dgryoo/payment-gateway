package com.ryoo.payment_gateway.settlement.repository;

import static com.querydsl.core.types.Projections.constructor;

import com.querydsl.jpa.impl.JPAQueryFactory;
import com.ryoo.payment_gateway.payment.domain.*;
import com.ryoo.payment_gateway.settlement.domain.*;
import com.ryoo.payment_gateway.settlement.service.Settlements.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class SettlementQueries {
  private final JPAQueryFactory query;

  public SettlementQueries(JPAQueryFactory query) {
    this.query = query;
  }

  private static final QSettlement s = QSettlement.settlement;
  private static final QSettlementItem i = QSettlementItem.settlementItem;
  private static final QPaymentEvent e = QPaymentEvent.paymentEvent;

  public boolean closedAfter(UUID merchant, OffsetDateTime from) {
    return query
            .selectOne()
            .from(s)
            .where(s.merchantId.eq(merchant), s.periodEnd.gt(from))
            .fetchFirst()
        != null;
  }

  public Optional<UUID> byPeriod(UUID merchant, OffsetDateTime start, OffsetDateTime end) {
    return Optional.ofNullable(
        query
            .select(s.id)
            .from(s)
            .where(s.merchantId.eq(merchant), s.periodStart.eq(start), s.periodEnd.eq(end))
            .fetchOne());
  }

  public Optional<OffsetDateTime> lastEnd(UUID merchant) {
    return Optional.ofNullable(
        query.select(s.periodEnd.max()).from(s).where(s.merchantId.eq(merchant)).fetchOne());
  }

  public boolean earlierEvents(UUID merchant, OffsetDateTime start) {
    var p = QPayment.payment;
    return query
            .selectOne()
            .from(e)
            .join(p)
            .on(p.id.eq(e.paymentId))
            .where(p.merchantId.eq(merchant), e.amountDelta.ne(0L), e.occurredAt.lt(start))
            .fetchFirst()
        != null;
  }

  private com.querydsl.jpa.impl.JPAQuery<Summary> summaries(UUID merchant) {
    var gross = i.gross.sumLong().coalesce(0L);
    var fee = i.fee.sumLong().coalesce(0L);
    return query
        .select(
            constructor(
                Summary.class, s.id, s.periodStart, s.periodEnd, gross, fee, gross.subtract(fee)))
        .from(s)
        .leftJoin(i)
        .on(i.settlementId.eq(s.id))
        .where(s.merchantId.eq(merchant))
        .groupBy(s.id, s.periodStart, s.periodEnd);
  }

  public Optional<Summary> summary(UUID merchant, UUID id) {
    return Optional.ofNullable(summaries(merchant).where(s.id.eq(id)).fetchOne());
  }

  public List<Summary> list(UUID merchant, OffsetDateTime before, int limit) {
    return summaries(merchant)
        .where(before == null ? null : s.periodEnd.lt(before))
        .orderBy(s.periodEnd.desc())
        .limit(limit)
        .fetch();
  }

  public List<Item> items(UUID id, UUID after, int limit) {
    var f = QFeeRule.feeRule;
    return query
        .select(constructor(Item.class, i.eventId, e.paymentId, i.ruleId, f.rate, i.gross, i.fee))
        .from(i)
        .join(f)
        .on(f.id.eq(i.ruleId))
        .join(e)
        .on(e.eventId.eq(i.eventId))
        .where(i.settlementId.eq(id), after == null ? null : i.eventId.gt(after))
        .orderBy(i.eventId.asc())
        .limit(limit)
        .fetch();
  }
}
