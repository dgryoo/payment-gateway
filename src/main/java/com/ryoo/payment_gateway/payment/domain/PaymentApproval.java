package com.ryoo.payment_gateway.payment.domain;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "payment_approval")
public class PaymentApproval {
  @Id private UUID paymentId;
  private UUID merchantId;
  private String approvalKey;

  @Column(columnDefinition = "char(64)")
  @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.CHAR)
  private String tokenDigest;

  protected PaymentApproval() {}
}
