package com.ryoo.payment_gateway.cancellation.repository;

import com.ryoo.payment_gateway.cancellation.domain.MockCardCancellation;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface MockCardCancellationRepository
    extends JpaRepository<MockCardCancellation, UUID>, MockCardCancellationRepositoryCustom {
  @Modifying
  @Transactional
  @Query(
      value =
          """
          insert into mock_card_cancellation(reference,approval_reference,amount,outcome,visible_at)
          values(:reference,:payment,:amount,:outcome,now()+:delay * interval '1 second')
          on conflict(reference) do nothing
          """,
      nativeQuery = true)
  void submit(UUID reference, UUID payment, long amount, String outcome, int delay);
}
