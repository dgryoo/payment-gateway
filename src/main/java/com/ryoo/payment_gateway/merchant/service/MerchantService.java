package com.ryoo.payment_gateway.merchant.service;

import com.ryoo.payment_gateway.merchant.domain.Merchant;
import com.ryoo.payment_gateway.merchant.repository.MerchantQueries;
import com.ryoo.payment_gateway.merchant.repository.MerchantRepository;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MerchantService {
  private final MerchantRepository merchants;

  private final MerchantQueries queries;

  public MerchantService(MerchantRepository merchants, MerchantQueries queries) {
    this.merchants = merchants;
    this.queries = queries;
  }

  @Transactional
  public Merchant register(String name) {
    return merchants.save(new Merchant(name.strip()));
  }

  @Transactional
  public Optional<Merchant> update(UUID id, String name, Merchant.Status status) {
    return queries
        .lock(id, LockModeType.PESSIMISTIC_WRITE)
        .map(
            m -> {
              m.update(name, status);
              return m;
            });
  }

  @Transactional(readOnly = true)
  public Optional<Merchant> find(UUID id) {
    return queries.find(id);
  }
}
