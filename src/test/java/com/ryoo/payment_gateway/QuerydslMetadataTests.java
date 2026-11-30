package com.ryoo.payment_gateway;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class QuerydslMetadataTests {
  @Test
  void generatesTypedPathsForJakartaEntity() {
    var probe = QHarnessProbe.harnessProbe;
    assertThat(probe.id.getType()).isEqualTo(Long.class);
    assertThat(probe.label.getMetadata().getName()).isEqualTo("label");
  }
}
