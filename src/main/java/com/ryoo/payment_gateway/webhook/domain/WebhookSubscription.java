package com.ryoo.payment_gateway.webhook.domain;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "webhook_subscription")
public class WebhookSubscription {
  @Id private UUID merchantId;
  private String url;

  protected WebhookSubscription() {}
}
