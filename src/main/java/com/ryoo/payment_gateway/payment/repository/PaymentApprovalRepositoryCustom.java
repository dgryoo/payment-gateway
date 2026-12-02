package com.ryoo.payment_gateway.payment.repository;

import java.util.Optional;
import java.util.UUID;

public interface PaymentApprovalRepositoryCustom {
  Optional<String> approvalDigest(UUID id, String key);
}
