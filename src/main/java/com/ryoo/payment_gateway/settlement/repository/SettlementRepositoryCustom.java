package com.ryoo.payment_gateway.settlement.repository;

import com.ryoo.payment_gateway.settlement.service.Settlements.Summary;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SettlementRepositoryCustom {
  boolean closedAfter(UUID merchant, OffsetDateTime from);

  Optional<UUID> byPeriod(UUID merchant, OffsetDateTime start, OffsetDateTime end);

  Optional<OffsetDateTime> lastEnd(UUID merchant);

  boolean earlierEvents(UUID merchant, OffsetDateTime start);

  Optional<Summary> summary(UUID merchant, UUID id);

  List<Summary> list(UUID merchant, OffsetDateTime before, int limit);
}
