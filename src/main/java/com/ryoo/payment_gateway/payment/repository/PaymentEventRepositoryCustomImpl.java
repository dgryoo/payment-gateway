package com.ryoo.payment_gateway.payment.repository;

import static com.querydsl.core.types.Projections.constructor;

import com.querydsl.jpa.impl.JPAQueryFactory;
import com.ryoo.payment_gateway.payment.domain.PaymentHistoryEntry;
import com.ryoo.payment_gateway.payment.domain.QPaymentEvent;
import java.util.List;
import java.util.UUID;

public class PaymentEventRepositoryCustomImpl implements PaymentEventRepositoryCustom {
  private final JPAQueryFactory query;

  public PaymentEventRepositoryCustomImpl(JPAQueryFactory query) {
    this.query = query;
  }

  @Override
  public List<PaymentHistoryEntry> history(UUID payment, long after, int limit) {
    var e = QPaymentEvent.paymentEvent;
    return query
        .select(
            constructor(
                PaymentHistoryEntry.class,
                e.eventId,
                e.sequence,
                e.status,
                e.cancellationId,
                e.amountDelta,
                e.occurredAt))
        .from(e)
        .where(e.paymentId.eq(payment), e.sequence.gt(after))
        .orderBy(e.sequence.asc())
        .limit(limit)
        .fetch();
  }
}
