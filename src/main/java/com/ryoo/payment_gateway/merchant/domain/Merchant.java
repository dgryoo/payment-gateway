package com.ryoo.payment_gateway.merchant.domain;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "merchant")
public class Merchant {
  public enum Status {
    ACTIVE,
    SUSPENDED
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

  public void update(String newName, Status newStatus) {
    if (newName != null) name = newName.strip();
    if (newStatus != null) status = newStatus;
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
