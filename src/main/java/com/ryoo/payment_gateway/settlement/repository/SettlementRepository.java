package com.ryoo.payment_gateway.settlement.repository;

import com.ryoo.payment_gateway.settlement.domain.Settlement;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface SettlementRepository
    extends JpaRepository<Settlement, UUID>, SettlementRepositoryCustom {

  @Modifying
  @Transactional
  @Query(
      value =
          """
          insert into settlement(id,merchant_id,period_start,period_end)
          values(:id,:merchant,:start,:end)
          """,
      nativeQuery = true)
  void open(UUID id, UUID merchant, OffsetDateTime start, OffsetDateTime end);
}
