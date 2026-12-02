package com.ryoo.payment_gateway.payment.repository;

import com.ryoo.payment_gateway.payment.domain.Payment;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.Repository;

public interface PaymentRepository extends Repository<Payment, UUID> {
  @Modifying
  @Query(
      value =
          "insert into payment(id,merchant_id,create_key,amount,status) values (:id,:merchant,:key,:amount,'READY') on conflict (merchant_id,create_key) do nothing",
      nativeQuery = true)
  int insert(UUID id, UUID merchant, String key, long amount);

  @Modifying
  @Query(
      value =
          "insert into payment_approval(payment_id,merchant_id,approval_key,token_digest) values (:id,:merchant,:key,:digest) on conflict do nothing",
      nativeQuery = true)
  int claim(UUID id, UUID merchant, String key, String digest);
}
