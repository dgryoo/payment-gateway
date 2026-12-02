package com.ryoo.payment_gateway.payment.repository;

import com.ryoo.payment_gateway.payment.domain.MockCardApproval;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface MockCardApprovalRepository
    extends JpaRepository<MockCardApproval, UUID>, MockCardApprovalRepositoryCustom {
  @Modifying
  @Transactional
  @Query(
      value =
          """
          insert into mock_card_approval(reference,amount,outcome,visible_at)
          values(:reference,:amount,:outcome,now()+:delay * interval '1 second')
          on conflict(reference) do nothing
          """,
      nativeQuery = true)
  void submit(UUID reference, long amount, String outcome, int delay);
}
