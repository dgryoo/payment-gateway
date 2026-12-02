package com.ryoo.payment_gateway.payment.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "mock_card_approval")
public class MockCardApproval {
  @Id private UUID reference;
  private long amount;
  private String outcome;
  private OffsetDateTime visibleAt;

  protected MockCardApproval() {}
}
