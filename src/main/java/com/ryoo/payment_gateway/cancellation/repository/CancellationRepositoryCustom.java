package com.ryoo.payment_gateway.cancellation.repository;

import com.ryoo.payment_gateway.cancellation.service.Cancellations.Entry;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CancellationRepositoryCustom {
  Optional<Entry> byKey(UUID merchant, String key);

  Optional<Entry> byId(UUID id);

  Optional<Entry> owned(UUID merchant, UUID payment, UUID id);

  List<Entry> pending();
}
