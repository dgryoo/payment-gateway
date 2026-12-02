package com.ryoo.payment_gateway.webhook.service;

import com.ryoo.payment_gateway.api.ApiProblem;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class WebhookDeliveries {
  private record Work(
      UUID eventId, String targetUrl, String payload, int attempts, UUID leaseToken) {}

  private final JdbcClient db;
  private final WebhookTransport transport;
  private final int maxAttempts;
  private final UUID merchant;

  public WebhookDeliveries(
      JdbcClient db,
      WebhookTransport transport,
      @Value("${pg.webhook.max-attempts:6}") int attempts,
      @Value("${pg.merchant.id:}") String merchant) {
    if (attempts < 1) throw new IllegalArgumentException("Positive webhook attempt limit required");
    this.db = db;
    this.transport = transport;
    maxAttempts = attempts;
    this.merchant = merchant.isBlank() ? null : UUID.fromString(merchant);
  }

  public String subscribe(UUID merchantId, String url) {
    String target = transport.target(url).toASCIIString();
    db.sql(
            """
      insert into webhook_subscription(merchant_id,url) values(?,?)
      on conflict(merchant_id) do update set url=excluded.url
      """)
        .params(merchantId, target)
        .update();
    return target;
  }

  @Scheduled(fixedDelayString = "${pg.webhook.poll-ms:2000}")
  public void deliver() {
    if (merchant == null) return;
    for (int i = 0; i < 20; i++) {
      var work =
          db.sql(
                  """
        with due as (
          select d.event_id from webhook_delivery d
          join payment_event e using(event_id) join payment p on p.id=e.payment_id
          where p.merchant_id=? and d.state in ('PENDING','SENDING') and d.next_attempt<=clock_timestamp()
          order by d.next_attempt limit 1 for update of d skip locked
        )
        update webhook_delivery d set state='SENDING',lease_token=gen_random_uuid(),attempts=attempts+1,
          next_attempt=clock_timestamp()+interval '30 seconds' from due where d.event_id=due.event_id
        returning d.event_id,target_url,payload,attempts,lease_token
        """)
              .param(merchant)
              .query(Work.class)
              .optional();
      if (work.isEmpty()) return;
      dispatch(work.get());
    }
  }

  public record DeliveryStatus(
      UUID eventId,
      String state,
      int attempts,
      Integer lastHttpStatus,
      java.time.OffsetDateTime nextAttempt) {}

  public DeliveryStatus status(UUID merchantId, UUID eventId) {
    return db.sql(
            """
        select d.event_id,d.state,d.attempts,d.last_http_status,d.next_attempt from webhook_delivery d
        join payment_event e using(event_id) join payment p on p.id=e.payment_id
        where p.merchant_id=? and d.event_id=?
        """)
        .params(merchantId, eventId)
        .query(DeliveryStatus.class)
        .optional()
        .orElseThrow(() -> new ApiProblem(404, "DELIVERY_NOT_FOUND"));
  }

  public DeliveryStatus redrive(UUID merchantId, UUID eventId) {
    status(merchantId, eventId);
    int count =
        db.sql(
                """
        update webhook_delivery set state='PENDING', attempts=0,next_attempt=clock_timestamp()
        where event_id=? and state='EXHAUSTED'
        """)
            .param(eventId)
            .update();
    if (count != 1) throw new ApiProblem(409, "DELIVERY_NOT_EXHAUSTED");
    return status(merchantId, eventId);
  }

  private void dispatch(Work w) {
    int code = 0;
    if (w.attempts() <= maxAttempts) {
      try {
        code = transport.send(w.targetUrl(), w.payload());
      } catch (IOException | ApiProblem ignored) {
        /* persisted retry below */
      }
    }
    boolean retryable = code == 0 || code == 408 || code == 429 || code >= 500;
    String state;
    if (code >= 200 && code < 300) state = "DELIVERED";
    else if (retryable && w.attempts() < maxAttempts) state = "PENDING";
    else state = "EXHAUSTED";
    long seconds = (1L << Math.min(w.attempts(), 10)) + ThreadLocalRandom.current().nextLong(3);
    db.sql(
            "update webhook_delivery set state=?,last_http_status=nullif(?,0),lease_token=null,next_attempt=clock_timestamp()+?*interval '1 second' where event_id=? and lease_token=?")
        .params(state, code, seconds, w.eventId(), w.leaseToken())
        .update();
  }
}
