package com.ryoo.payment_gateway.cancellation.repository;

import com.querydsl.jpa.impl.JPAQueryFactory;
import com.ryoo.payment_gateway.cancellation.domain.QMockCardCancellation;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

public class MockCardCancellationRepositoryCustomImpl
    implements MockCardCancellationRepositoryCustom {
  private final JPAQueryFactory query;

  public MockCardCancellationRepositoryCustomImpl(JPAQueryFactory query) {
    this.query = query;
  }

  @Override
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
