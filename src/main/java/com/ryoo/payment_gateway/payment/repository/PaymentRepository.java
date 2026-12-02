package com.ryoo.payment_gateway.payment.repository;

import com.ryoo.payment_gateway.payment.domain.Payment;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PaymentRepository extends JpaRepository<Payment, UUID>, PaymentRepositoryCustom {
  @Modifying
  @Query(
      value =
          "insert into payment(id,merchant_id,create_key,amount,status) values (:id,:merchant,:key,:amount,'READY') on conflict (merchant_id,create_key) do nothing",
      nativeQuery = true)
  int insert(UUID id, UUID merchant, String key, long amount);
}
