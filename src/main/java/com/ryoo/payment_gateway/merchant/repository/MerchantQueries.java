package com.ryoo.payment_gateway.merchant.repository;

import com.querydsl.jpa.impl.JPAQueryFactory;
import com.ryoo.payment_gateway.merchant.domain.*;
import jakarta.persistence.LockModeType;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class MerchantQueries {
  private final JPAQueryFactory query;

  public MerchantQueries(JPAQueryFactory query) {
    this.query = query;
  }

  private static final QMerchant m = QMerchant.merchant;

  public Optional<Merchant> find(UUID id) {
    return Optional.ofNullable(query.selectFrom(m).where(m.id.eq(id)).fetchOne());
  }

  public Optional<Merchant> lock(UUID id, LockModeType mode) {
    return Optional.ofNullable(query.selectFrom(m).where(m.id.eq(id)).setLockMode(mode).fetchOne());
  }
}
