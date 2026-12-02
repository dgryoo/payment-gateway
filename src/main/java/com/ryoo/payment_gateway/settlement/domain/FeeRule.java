package com.ryoo.payment_gateway.settlement.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "fee_rule")
public class FeeRule {
  @Id private UUID id;
  private UUID merchantId;
  private BigDecimal rate;
  private OffsetDateTime effectiveFrom;
  private boolean refundFee;

  protected FeeRule() {}
}
