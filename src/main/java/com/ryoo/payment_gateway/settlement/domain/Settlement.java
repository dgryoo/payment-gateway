package com.ryoo.payment_gateway.settlement.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "settlement")
public class Settlement {
  @Id private UUID id;
  private UUID merchantId;
  private OffsetDateTime periodStart;
  private OffsetDateTime periodEnd;

  protected Settlement() {}
}
