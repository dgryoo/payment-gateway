package com.ryoo.payment_gateway.cancellation.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "cancellation")
public class Cancellation {
  @Id private UUID id;
  private UUID paymentId;
  private UUID merchantId;
  private String requestKey;
  private String mode;
  private long amount;
  private String status;
  private OffsetDateTime updatedAt;

  protected Cancellation() {}
}
