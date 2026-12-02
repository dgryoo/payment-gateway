package com.ryoo.payment_gateway.merchant.repository;

import com.querydsl.jpa.impl.JPAQueryFactory;
import com.ryoo.payment_gateway.merchant.domain.Merchant;
import com.ryoo.payment_gateway.merchant.domain.QMerchant;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;

public class MerchantRepositoryCustomImpl implements MerchantRepositoryCustom {
  private final JPAQueryFactory query;

  public MerchantRepositoryCustomImpl(JPAQueryFactory query) {
    this.query = query;
  }

  private static final QMerchant m = QMerchant.merchant;

  @Override
  public Optional<Merchant> find(UUID id) {
    return Optional.ofNullable(query.selectFrom(m).where(m.id.eq(id)).fetchOne());
  }

  @Override
  public Optional<Merchant> lock(UUID id, LockModeType mode) {
    return Optional.ofNullable(query.selectFrom(m).where(m.id.eq(id)).setLockMode(mode).fetchOne());
  }
}
