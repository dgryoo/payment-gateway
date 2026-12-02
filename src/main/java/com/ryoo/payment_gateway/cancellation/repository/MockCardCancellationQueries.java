package com.ryoo.payment_gateway.cancellation.repository;

import com.querydsl.jpa.impl.JPAQueryFactory;
import com.ryoo.payment_gateway.cancellation.domain.QMockCardCancellation;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class MockCardCancellationQueries {
  private final JPAQueryFactory query;

  public MockCardCancellationQueries(JPAQueryFactory query) {
    this.query = query;
  }

  public Optional<String> outcome(UUID reference) {
    var card = QMockCardCancellation.mockCardCancellation;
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
