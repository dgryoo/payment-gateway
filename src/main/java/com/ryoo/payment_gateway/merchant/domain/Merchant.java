package com.ryoo.payment_gateway.merchant.domain;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
public class Merchant {
  public enum Status {
    ACTIVE
  }

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(nullable = false)
  private String name;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private Status status;

  protected Merchant() {}

  public Merchant(String name) {
    this.name = name;
    this.status = Status.ACTIVE;
  }

  public UUID getId() {
    return id;
  }

  public String getName() {
    return name;
  }

  public Status getStatus() {
    return status;
  }
}
