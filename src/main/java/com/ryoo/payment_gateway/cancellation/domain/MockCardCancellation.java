package com.ryoo.payment_gateway.cancellation.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "mock_card_cancellation")
public class MockCardCancellation {
  @Id private UUID reference;
  private UUID approvalReference;
  private long amount;
  private String outcome;
  private OffsetDateTime visibleAt;

  protected MockCardCancellation() {}
}
