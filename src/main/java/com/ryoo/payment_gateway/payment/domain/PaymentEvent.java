package com.ryoo.payment_gateway.payment.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "payment_event")
@IdClass(PaymentEvent.Key.class)
public class PaymentEvent {
  public record Key(UUID paymentId, long sequence) implements java.io.Serializable {}

  @Id private UUID paymentId;
  @Id private long sequence;
  private String status;
  private OffsetDateTime occurredAt;
  private UUID eventId;
  private UUID cancellationId;
  private long amountDelta;

  protected PaymentEvent() {}
}
