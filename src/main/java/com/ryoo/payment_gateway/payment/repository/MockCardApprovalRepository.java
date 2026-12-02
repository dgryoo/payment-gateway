package com.ryoo.payment_gateway.payment.repository;

import com.ryoo.payment_gateway.payment.domain.MockCardApproval;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.Repository;
import org.springframework.transaction.annotation.Transactional;

public interface MockCardApprovalRepository extends Repository<MockCardApproval, UUID> {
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
