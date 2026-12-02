package com.ryoo.payment_gateway.payment.repository;

import com.ryoo.payment_gateway.payment.domain.PaymentApproval;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PaymentApprovalRepository
    extends JpaRepository<PaymentApproval, UUID>, PaymentApprovalRepositoryCustom {
  @Modifying
  @Query(
      value =
          "insert into payment_approval(payment_id,merchant_id,approval_key,token_digest) values (:id,:merchant,:key,:digest) on conflict do nothing",
      nativeQuery = true)
  int claim(UUID id, UUID merchant, String key, String digest);
}
