package com.ryoo.payment_gateway;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "harness_probe")
class HarnessProbe {
  @Id private Long id;
  private String label;
}
