package com.ryoo.payment_gateway.payment.repository;

import com.querydsl.jpa.impl.JPAQueryFactory;
import com.ryoo.payment_gateway.payment.domain.*;
import jakarta.persistence.LockModeType;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class PaymentQueries {
  private final JPAQueryFactory query;

  public PaymentQueries(JPAQueryFactory query) {
    this.query = query;
  }

  private static final QPayment p = QPayment.payment;

  public Optional<Payment> owned(UUID id, UUID merchant) {
    return Optional.ofNullable(
        query.selectFrom(p).where(p.id.eq(id), p.merchantId.eq(merchant)).fetchOne());
  }

  public Payment byCreationKey(UUID merchant, String key) {
    return query.selectFrom(p).where(p.merchantId.eq(merchant), p.createKey.eq(key)).fetchOne();
  }

  public Optional<Payment> lockOwned(UUID id, UUID merchant) {
    return Optional.ofNullable(
        query
            .selectFrom(p)
            .where(p.id.eq(id), p.merchantId.eq(merchant))
            .setLockMode(LockModeType.PESSIMISTIC_WRITE)
            .fetchOne());
  }

  public Payment lock(UUID id) {
    return query
        .selectFrom(p)
        .where(p.id.eq(id))
        .setLockMode(LockModeType.PESSIMISTIC_WRITE)
        .fetchOne();
  }

  public Optional<String> approvalDigest(UUID id, String key) {
    var a = QPaymentApproval.paymentApproval;
    return Optional.ofNullable(
        query
            .select(a.tokenDigest)
            .from(a)
            .where(a.paymentId.eq(id), a.approvalKey.eq(key))
            .fetchOne());
  }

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
