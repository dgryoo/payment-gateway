package com.ryoo.payment_gateway.merchant.repository;

import com.ryoo.payment_gateway.merchant.domain.Merchant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MerchantRepository
    extends JpaRepository<Merchant, UUID>, MerchantRepositoryCustom {}
