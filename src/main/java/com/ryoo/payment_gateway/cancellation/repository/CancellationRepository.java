package com.ryoo.payment_gateway.cancellation.repository;

import com.ryoo.payment_gateway.cancellation.domain.Cancellation;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface CancellationRepository
    extends JpaRepository<Cancellation, UUID>, CancellationRepositoryCustom {
  @Modifying
  @Transactional
  @Query(
      value =
          """
          insert into cancellation(id,payment_id,merchant_id,request_key,mode,amount,status) values (:id,:payment,:merchant,:key,:mode,:amount,'PROCESSING')
          on conflict do nothing
          """,
      nativeQuery = true)
  int claim(UUID id, UUID payment, UUID merchant, String key, String mode, long amount);

  @Modifying
  @Transactional
  @Query(
      value =
          """
          update cancellation
          set status=:status,updated_at=clock_timestamp()
          where id=:id
          """,
      nativeQuery = true)
  void updateStatus(UUID id, String status);
}
