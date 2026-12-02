package com.ryoo.payment_gateway.payment.repository;

import java.util.Optional;
import java.util.UUID;

public interface MockCardApprovalRepositoryCustom {
  Optional<String> outcome(UUID reference);
}
