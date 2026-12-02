package com.ryoo.payment_gateway.merchant.repository;

import com.ryoo.payment_gateway.merchant.domain.Merchant;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;

public interface MerchantRepositoryCustom {
  Optional<Merchant> find(UUID id);

  Optional<Merchant> lock(UUID id, LockModeType mode);
}
