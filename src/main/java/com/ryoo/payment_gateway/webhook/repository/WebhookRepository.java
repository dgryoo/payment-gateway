package com.ryoo.payment_gateway.webhook.repository;

import com.ryoo.payment_gateway.webhook.domain.WebhookDelivery;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.Repository;
import org.springframework.transaction.annotation.Transactional;

public interface WebhookRepository extends Repository<WebhookDelivery, UUID> {
  @Modifying
  @Transactional
  @Query(
      value =
          """
          insert into webhook_subscription(merchant_id,url)
          values(:merchant,:url)
          on conflict(merchant_id) do update
          set url=excluded.url
          """,
      nativeQuery = true)
  void subscribe(UUID merchant, String url);

  @Modifying
  @Transactional
  @Query(
      value =
          """
          with due as (
            select d.event_id from webhook_delivery d
            join payment_event e using(event_id) join payment p on p.id=e.payment_id
            where p.merchant_id=:merchant and d.state in ('PENDING','SENDING') and d.next_attempt<=clock_timestamp()
            order by d.next_attempt limit 1 for update of d skip locked
          )
          update webhook_delivery d set state='SENDING',lease_token=:token,attempts=attempts+1,
            next_attempt=clock_timestamp()+interval '30 seconds' from due where d.event_id=due.event_id
          """,
      nativeQuery = true)
  int claim(UUID merchant, UUID token);

  @Modifying
  @Transactional
  @Query(
      value =
          """
          update webhook_delivery
          set state='PENDING',attempts=0,next_attempt=clock_timestamp()
          where event_id=:id and state='EXHAUSTED'
          """,
      nativeQuery = true)
  int redrive(UUID id);

  @Modifying
  @Transactional
  @Query(
      value =
          """
          update webhook_delivery
          set state=:state,last_http_status=nullif(:code,0),lease_token=null,next_attempt=clock_timestamp()+:seconds * interval '1 second'
          where event_id=:id and lease_token=:token
          """,
      nativeQuery = true)
  void finish(String state, int code, long seconds, UUID id, UUID token);
}
