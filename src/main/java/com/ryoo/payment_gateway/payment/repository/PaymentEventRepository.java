package com.ryoo.payment_gateway.payment.repository;

import com.ryoo.payment_gateway.payment.domain.PaymentEvent;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface PaymentEventRepository
    extends JpaRepository<PaymentEvent, PaymentEvent.Key>, PaymentEventRepositoryCustom {
  @Modifying
  @Transactional
  @Query(
      value =
          """
          insert into payment_event(payment_id,sequence,status,cancellation_id,amount_delta)
          values(:id,:seq,:status,:cancellation,:delta)
          """,
      nativeQuery = true)
  void append(UUID id, long seq, String status, UUID cancellation, long delta);

  @Modifying
  @Transactional
  @Query(
      value =
          """
          INSERT INTO webhook_delivery(event_id,target_url,payload)
          SELECT e.event_id,s.url,jsonb_build_object(
            'eventId',e.event_id,'sequence',e.sequence,'paymentId',e.payment_id,
            'cancellationId',e.cancellation_id,'occurredAt',e.occurred_at,
            'type',(CASE WHEN e.cancellation_id IS NULL THEN 'PAYMENT_' ELSE 'CANCELLATION_' END)||e.status,
            'amountDelta',e.amount_delta)::text
          FROM payment_event e JOIN payment p ON p.id=e.payment_id JOIN webhook_subscription s ON s.merchant_id=p.merchant_id WHERE e.payment_id=:id AND e.sequence=:seq
          """,
      nativeQuery = true)
  void enqueue(UUID id, long seq);
}
