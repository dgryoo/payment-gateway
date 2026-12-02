package com.ryoo.payment_gateway.webhook.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "webhook_delivery")
public class WebhookDelivery {
  @Id private UUID eventId;
  private String targetUrl;
  private String payload;
  private String state;
  private int attempts;
  private OffsetDateTime nextAttempt;
  private Integer lastHttpStatus;
  private UUID leaseToken;

  protected WebhookDelivery() {}
}
