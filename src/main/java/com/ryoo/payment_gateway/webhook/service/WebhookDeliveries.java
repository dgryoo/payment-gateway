package com.ryoo.payment_gateway.webhook.service;

import com.ryoo.payment_gateway.api.ApiProblem;
import com.ryoo.payment_gateway.webhook.repository.*;
import com.ryoo.payment_gateway.webhook.repository.WebhookSubscriptionRepository;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class WebhookDeliveries {
  public record Work(
      UUID eventId, String targetUrl, String payload, int attempts, UUID leaseToken) {}

  private final WebhookSubscriptionRepository subscriptions;
  private final WebhookDeliveryRepository deliveries;
  private final DeliveryClaims claims;
  private final WebhookTransport transport;
  private final int maxAttempts;
  private final UUID merchant;

  public WebhookDeliveries(
      WebhookSubscriptionRepository subscriptions,
      WebhookDeliveryRepository deliveries,
      DeliveryClaims claims,
      WebhookTransport transport,
      @Value("${pg.webhook.max-attempts:6}") int attempts,
      @Value("${pg.merchant.id:}") String merchant) {
    if (attempts < 1) throw new IllegalArgumentException("Positive webhook attempt limit required");
    this.subscriptions = subscriptions;
    this.deliveries = deliveries;
    this.claims = claims;
    this.transport = transport;
    maxAttempts = attempts;
    this.merchant = merchant.isBlank() ? null : UUID.fromString(merchant);
  }

  public String subscribe(UUID merchantId, String url) {
    String target = transport.target(url).toASCIIString();
    subscriptions.subscribe(merchantId, target);
    return target;
  }

  @Scheduled(fixedDelayString = "${pg.webhook.poll-ms:2000}")
  public void deliver() {
    if (merchant == null) return;
    for (int i = 0; i < 20; i++) {
      var work = claims.claim(merchant);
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
    return deliveries
        .status(merchantId, eventId)
        .orElseThrow(() -> new ApiProblem(404, "DELIVERY_NOT_FOUND"));
  }

  public DeliveryStatus redrive(UUID merchantId, UUID eventId) {
    status(merchantId, eventId);
    int count = deliveries.redrive(eventId);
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
    deliveries.finish(state, code, seconds, w.eventId(), w.leaseToken());
  }
}
