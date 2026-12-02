package com.ryoo.payment_gateway.payment.repository;

import com.querydsl.jpa.impl.JPAQueryFactory;
import com.ryoo.payment_gateway.payment.domain.QPaymentApproval;
import java.util.Optional;
import java.util.UUID;

public class PaymentApprovalRepositoryCustomImpl implements PaymentApprovalRepositoryCustom {
  private final JPAQueryFactory query;

  public PaymentApprovalRepositoryCustomImpl(JPAQueryFactory query) {
    this.query = query;
  }

  @Override
  public Optional<String> approvalDigest(UUID id, String key) {
    var a = QPaymentApproval.paymentApproval;
    return Optional.ofNullable(
        query
            .select(a.tokenDigest)
            .from(a)
            .where(a.paymentId.eq(id), a.approvalKey.eq(key))
            .fetchOne());
  }
}
