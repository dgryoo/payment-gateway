package com.ryoo.payment_gateway.settlement.repository;

import com.ryoo.payment_gateway.settlement.domain.FeeRule;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface FeeRuleRepository extends JpaRepository<FeeRule, UUID>, FeeRuleRepositoryCustom {
  @Modifying
  @Transactional
  @Query(
      value =
          """
          insert into fee_rule(id,merchant_id,rate,effective_from,refund_fee)
          values(:id,:merchant,:rate,:from,:refundFee)
          on conflict do nothing
          """,
      nativeQuery = true)
  int addRule(UUID id, UUID merchant, BigDecimal rate, OffsetDateTime from, boolean refundFee);
}
