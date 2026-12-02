package com.ryoo.payment_gateway.cancellation.repository;

import static com.querydsl.core.types.Projections.constructor;

import com.querydsl.jpa.impl.JPAQueryFactory;
import com.ryoo.payment_gateway.cancellation.domain.QCancellation;
import com.ryoo.payment_gateway.cancellation.service.Cancellations.Entry;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class CancellationRepositoryCustomImpl implements CancellationRepositoryCustom {
  private final JPAQueryFactory query;

  public CancellationRepositoryCustomImpl(JPAQueryFactory query) {
    this.query = query;
  }

  private static final QCancellation c = QCancellation.cancellation;

  private com.querydsl.jpa.impl.JPAQuery<Entry> entries() {
    return query
        .select(constructor(Entry.class, c.id, c.paymentId, c.mode, c.amount, c.status))
        .from(c);
  }

  @Override
  public Optional<Entry> byKey(UUID merchant, String key) {
    return Optional.ofNullable(
        entries().where(c.merchantId.eq(merchant), c.requestKey.eq(key)).fetchOne());
  }

  @Override
  public Optional<Entry> byId(UUID id) {
    return Optional.ofNullable(entries().where(c.id.eq(id)).fetchOne());
  }

  @Override
  public Optional<Entry> owned(UUID merchant, UUID payment, UUID id) {
    return Optional.ofNullable(
        entries()
            .where(c.id.eq(id), c.paymentId.eq(payment), c.merchantId.eq(merchant))
            .fetchOne());
  }

  @Override
  public List<Entry> pending() {
    return entries()
        .where(
            c.status.in("PROCESSING", "UNKNOWN"),
            c.updatedAt.lt(OffsetDateTime.now().minusSeconds(1)))
        .orderBy(c.updatedAt.asc())
        .limit(100)
        .fetch();
  }
}
