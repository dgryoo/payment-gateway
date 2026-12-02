package com.ryoo.payment_gateway.payment.repository;

import com.ryoo.payment_gateway.payment.domain.Payment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepositoryCustom {
  Optional<Payment> owned(UUID id, UUID merchant);

  Payment byCreationKey(UUID merchant, String key);

  Optional<Payment> lockOwned(UUID id, UUID merchant);

  Payment lock(UUID id);

  List<Payment> pending();
}
