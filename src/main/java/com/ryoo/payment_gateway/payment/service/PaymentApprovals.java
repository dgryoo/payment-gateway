package com.ryoo.payment_gateway.payment.service;

import com.ryoo.payment_gateway.payment.domain.Payment;
import com.ryoo.payment_gateway.payment.repository.PaymentRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
@EnableScheduling
public class PaymentApprovals {
  private final PaymentTransactions transactions;
  private final MockCardIssuer issuer;
  private final PaymentRepository payments;

  public PaymentApprovals(
      PaymentTransactions transactions, MockCardIssuer issuer, PaymentRepository payments) {
    this.transactions = transactions;
    this.issuer = issuer;
    this.payments = payments;
  }

  public Optional<Payment> approve(UUID merchant, UUID id, String key, String token) {
    return transactions
        .begin(merchant, id, key, digest(token))
        .map(
            claim -> {
              if (!claim.acquired()) return claim.payment();
              return transactions.finish(id, issuer.submit(id, claim.payment().getAmount()));
            });
  }

  @Scheduled(fixedDelayString = "${pg.reconcile-ms:5000}")
  public void reconcile() {
    for (Payment payment : payments.pending()) {
      UUID reference = payment.getId();
      var result =
          issuer.lookup(reference).orElseGet(() -> issuer.submit(reference, payment.getAmount()));
      transactions.finish(reference, result);
    }
  }

  private static String digest(String value) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
