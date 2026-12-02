package com.ryoo.payment_gateway.webhook.service;

import com.ryoo.payment_gateway.webhook.repository.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DeliveryClaims {
  private final WebhookDeliveryRepository deliveries;

  public DeliveryClaims(WebhookDeliveryRepository deliveries) {
    this.deliveries = deliveries;
  }

  @Transactional
  public Optional<WebhookDeliveries.Work> claim(UUID merchant) {
    UUID token = UUID.randomUUID();
    if (deliveries.claim(merchant, token) == 0) return Optional.empty();
    return Optional.of(deliveries.claimed(token).orElseThrow());
  }
}
