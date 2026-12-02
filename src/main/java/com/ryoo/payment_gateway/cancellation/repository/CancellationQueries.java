package com.ryoo.payment_gateway.cancellation.repository;

import static com.querydsl.core.types.Projections.constructor;

import com.querydsl.jpa.impl.JPAQueryFactory;
import com.ryoo.payment_gateway.cancellation.domain.QCancellation;
import com.ryoo.payment_gateway.cancellation.service.Cancellations.Entry;
import com.ryoo.payment_gateway.cancellation.service.Cancellations.Event;
import com.ryoo.payment_gateway.payment.domain.QPaymentEvent;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class CancellationQueries {
  private final JPAQueryFactory query;

  public CancellationQueries(JPAQueryFactory query) {
    this.query = query;
  }

  private static final QCancellation c = QCancellation.cancellation;

  private com.querydsl.jpa.impl.JPAQuery<Entry> entries() {
    return query
        .select(constructor(Entry.class, c.id, c.paymentId, c.mode, c.amount, c.status))
        .from(c);
  }

  public Optional<Entry> byKey(UUID merchant, String key) {
    return Optional.ofNullable(
        entries().where(c.merchantId.eq(merchant), c.requestKey.eq(key)).fetchOne());
  }

  public Optional<Entry> byId(UUID id) {
    return Optional.ofNullable(entries().where(c.id.eq(id)).fetchOne());
  }

  public Optional<Entry> owned(UUID merchant, UUID payment, UUID id) {
    return Optional.ofNullable(
        entries()
            .where(c.id.eq(id), c.paymentId.eq(payment), c.merchantId.eq(merchant))
            .fetchOne());
  }

  public List<Entry> pending() {
    return entries()
        .where(
            c.status.in("PROCESSING", "UNKNOWN"),
            c.updatedAt.lt(OffsetDateTime.now().minusSeconds(1)))
        .orderBy(c.updatedAt.asc())
        .limit(100)
        .fetch();
  }

  public List<Event> history(UUID payment, long after, int limit) {
    var e = QPaymentEvent.paymentEvent;
    return query
        .select(
            constructor(
                Event.class,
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
