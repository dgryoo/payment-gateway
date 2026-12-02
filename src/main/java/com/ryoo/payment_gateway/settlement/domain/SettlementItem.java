package com.ryoo.payment_gateway.settlement.domain;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "settlement_item")
public class SettlementItem {
  @Id private UUID eventId;
  private UUID settlementId;
  private UUID ruleId;
  private long gross;
  private long fee;

  protected SettlementItem() {}
}
