package com.ryoo.payment_gateway.payment.repository;

import com.ryoo.payment_gateway.payment.domain.Payment;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.Repository;

public interface PaymentRepository extends Repository<Payment, UUID> {
  @Query(value = "select status from merchant where id=:id for share", nativeQuery = true)
  String merchantStatus(UUID id);

  Optional<Payment> findByIdAndMerchantId(UUID id, UUID merchantId);

  @Query(
      value = "select * from payment where merchant_id=:merchant and create_key=:key",
      nativeQuery = true)
  Payment byCreationKey(UUID merchant, String key);

  @Modifying
  @Query(
      value =
          "insert into payment(id,merchant_id,create_key,amount,status) values (:id,:merchant,:key,:amount,'READY') on conflict (merchant_id,create_key) do nothing",
      nativeQuery = true)
  int insert(UUID id, UUID merchant, String key, long amount);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from Payment p where p.id=:id and p.merchantId=:merchant")
  Optional<Payment> lockOwned(UUID id, UUID merchant);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from Payment p where p.id=:id")
  Payment lock(UUID id);

  @Modifying
  @Query(
      value =
          "insert into payment_approval(payment_id,merchant_id,approval_key,token_digest) values (:id,:merchant,:key,:digest) on conflict do nothing",
      nativeQuery = true)
  int claim(UUID id, UUID merchant, String key, String digest);

  @Query(
      value =
          "select token_digest from payment_approval where payment_id=:id and approval_key=:key",
      nativeQuery = true)
  Optional<String> approvalDigest(UUID id, String key);

  @Modifying
  @Query(
      value =
          "insert into payment_event(payment_id,sequence,status,amount_delta) select id,:seq,:status,case when :status='APPROVED' then amount else 0 end from payment where id=:id",
      nativeQuery = true)
  void appendEvent(UUID id, long seq, String status);

  @Query(
      value =
          "select * from payment where status in ('APPROVING','UNKNOWN') and updated_at < now() - interval '1 second' order by updated_at, id limit 100",
      nativeQuery = true)
  List<Payment> pending();
}
