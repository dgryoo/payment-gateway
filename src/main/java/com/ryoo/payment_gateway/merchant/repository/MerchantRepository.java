package com.ryoo.payment_gateway.merchant.repository;

import com.ryoo.payment_gateway.merchant.domain.Merchant;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface MerchantRepository extends Repository<Merchant, UUID> {
  Merchant save(Merchant merchant);
}
