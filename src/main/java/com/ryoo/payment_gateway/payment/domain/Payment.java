package com.ryoo.payment_gateway.payment.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment")
public class Payment {
  public enum Status {
    READY,
    APPROVING,
    UNKNOWN,
    APPROVED,
    DECLINED,
    PARTIALLY_CANCELED,
    CANCELED
  }

  @Id private UUID id;
  private UUID merchantId;
  private String createKey;

  public long recordCancellation(long refund) {
    canceledAmount += refund;
    if (refund > 0) status = canceledAmount == amount ? Status.CANCELED : Status.PARTIALLY_CANCELED;
    sequence++;
    updatedAt = Instant.now();
    return sequence;
  }

  private long amount;

  @Enumerated(EnumType.STRING)
  private Status status;

  private long canceledAmount;

  public long getCanceledAmount() {
    return canceledAmount;
  }

  private long sequence;
  private Instant updatedAt;

  protected Payment() {}

  public UUID getId() {
    return id;
  }

  public long getAmount() {
    return amount;
  }

  public Status getStatus() {
    return status;
  }

  public long getSequence() {
    return sequence;
  }

  public boolean isPending() {
    return status == Status.APPROVING || status == Status.UNKNOWN;
  }

  public void deferNextCheck() {
    updatedAt = Instant.now();
  }

  public void transition(Status next) {
    boolean allowed =
        switch (status) {
          case READY -> next == Status.APPROVING;
          case APPROVING ->
              next == Status.UNKNOWN || next == Status.APPROVED || next == Status.DECLINED;
          case UNKNOWN -> next == Status.APPROVED || next == Status.DECLINED;
          default -> false;
        };
    if (!allowed) throw new IllegalStateException("Invalid payment transition");
    status = next;
    sequence++;
    updatedAt = Instant.now();
  }
}
