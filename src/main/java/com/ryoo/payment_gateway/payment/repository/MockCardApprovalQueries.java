package com.ryoo.payment_gateway.payment.repository;

import com.querydsl.jpa.impl.JPAQueryFactory;
import com.ryoo.payment_gateway.payment.domain.QMockCardApproval;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class MockCardApprovalQueries {
  private final JPAQueryFactory query;

  public MockCardApprovalQueries(JPAQueryFactory query) {
    this.query = query;
  }

  public Optional<String> outcome(UUID reference) {
    var card = QMockCardApproval.mockCardApproval;
    var visible =
        new com.querydsl.core.types.dsl.CaseBuilder()
            .when(
                card.visibleAt.loe(
                    com.querydsl.core.types.dsl.DateTimeExpression.currentTimestamp(
                        OffsetDateTime.class)))
            .then(card.outcome)
            .otherwise("UNKNOWN");
    return Optional.ofNullable(
        query.select(visible).from(card).where(card.reference.eq(reference)).fetchOne());
  }
}
