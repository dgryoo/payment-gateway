package com.ryoo.payment_gateway.cancellation.repository;

import java.util.Optional;
import java.util.UUID;

public interface MockCardCancellationRepositoryCustom {
  Optional<String> outcome(UUID reference);
}
