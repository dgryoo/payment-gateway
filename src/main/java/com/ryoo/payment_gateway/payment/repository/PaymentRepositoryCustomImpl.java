package com.ryoo.payment_gateway.payment.repository;

import com.querydsl.jpa.impl.JPAQueryFactory;
import com.ryoo.payment_gateway.payment.domain.Payment;
import com.ryoo.payment_gateway.payment.domain.QPayment;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class PaymentRepositoryCustomImpl implements PaymentRepositoryCustom {
  private final JPAQueryFactory query;

  public PaymentRepositoryCustomImpl(JPAQueryFactory query) {
    this.query = query;
  }

  private static final QPayment p = QPayment.payment;

  @Override
  public Optional<Payment> owned(UUID id, UUID merchant) {
    return Optional.ofNullable(
        query.selectFrom(p).where(p.id.eq(id), p.merchantId.eq(merchant)).fetchOne());
  }

  @Override
  public Payment byCreationKey(UUID merchant, String key) {
    return query.selectFrom(p).where(p.merchantId.eq(merchant), p.createKey.eq(key)).fetchOne();
  }

  @Override
  public Optional<Payment> lockOwned(UUID id, UUID merchant) {
    return Optional.ofNullable(
        query
            .selectFrom(p)
            .where(p.id.eq(id), p.merchantId.eq(merchant))
            .setLockMode(LockModeType.PESSIMISTIC_WRITE)
            .fetchOne());
  }

  @Override
  public Payment lock(UUID id) {
    return query
        .selectFrom(p)
        .where(p.id.eq(id))
        .setLockMode(LockModeType.PESSIMISTIC_WRITE)
        .fetchOne();
  }

  @Override
  public List<Payment> pending() {
    return query
        .selectFrom(p)
        .where(
            p.status.in(Payment.Status.APPROVING, Payment.Status.UNKNOWN),
            p.updatedAt.lt(Instant.now().minusSeconds(1)))
        .orderBy(p.updatedAt.asc(), p.id.asc())
        .limit(100)
        .fetch();
  }
}
