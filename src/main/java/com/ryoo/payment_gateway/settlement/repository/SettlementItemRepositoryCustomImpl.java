package com.ryoo.payment_gateway.settlement.repository;

import static com.querydsl.core.types.Projections.constructor;

import com.querydsl.jpa.impl.JPAQueryFactory;
import com.ryoo.payment_gateway.payment.domain.QPaymentEvent;
import com.ryoo.payment_gateway.settlement.domain.QFeeRule;
import com.ryoo.payment_gateway.settlement.domain.QSettlementItem;
import com.ryoo.payment_gateway.settlement.service.Settlements.Item;
import java.util.List;
import java.util.UUID;

public class SettlementItemRepositoryCustomImpl implements SettlementItemRepositoryCustom {
  private final JPAQueryFactory query;

  public SettlementItemRepositoryCustomImpl(JPAQueryFactory query) {
    this.query = query;
  }

  private static final QSettlementItem i = QSettlementItem.settlementItem;
  private static final QPaymentEvent e = QPaymentEvent.paymentEvent;

  @Override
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
