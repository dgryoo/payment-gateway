package com.ryoo.payment_gateway.payment.service;

import com.ryoo.payment_gateway.api.ApiProblem;
import com.ryoo.payment_gateway.payment.domain.Payment;
import com.ryoo.payment_gateway.payment.domain.Payment.Status;
import com.ryoo.payment_gateway.payment.repository.PaymentRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class PaymentTransactions {
  public record Claim(Payment payment, boolean acquired) {}

  private final PaymentRepository payments;

  public PaymentTransactions(PaymentRepository payments) {
    this.payments = payments;
  }

  public Payment create(UUID merchant, String key, long amount) {
    requireActive(merchant);
    UUID candidate = UUID.randomUUID();
    int inserted = payments.insert(candidate, merchant, key, amount);
    Payment payment = payments.byCreationKey(merchant, key);
    if (payment.getAmount() != amount) throw new PaymentConflict("IDEMPOTENCY_CONFLICT");
    if (inserted == 1) record(payment);
    return payment;
  }

  @Transactional(readOnly = true)
  public Optional<Payment> find(UUID merchant, UUID id) {
    return payments.findByIdAndMerchantId(id, merchant);
  }

  public Optional<Claim> begin(UUID merchant, UUID id, String key, String digest) {
    requireActive(merchant);
    return payments
        .lockOwned(id, merchant)
        .map(
            payment -> {
              var existing = payments.approvalDigest(id, key);
              if (existing.isPresent()) {
                if (!existing.get().equals(digest))
                  throw new PaymentConflict("IDEMPOTENCY_CONFLICT");
                return new Claim(payment, false);
              }
              if (payment.getStatus() != Status.READY)
                throw new PaymentConflict("APPROVAL_CONFLICT");
              if (payments.claim(id, merchant, key, digest) == 0)
                throw new PaymentConflict("IDEMPOTENCY_CONFLICT");
              payment.transition(Status.APPROVING);
              record(payment);
              return new Claim(payment, true);
            });
  }

  public Payment finish(UUID id, Status observed) {
    Payment payment = payments.lock(id);
    if (payment.isPending() && payment.getStatus() != observed) {
      payment.transition(observed);
      record(payment);
    } else if (payment.isPending()) {
      payment.deferNextCheck();
    }
    return payment;
  }

  private void requireActive(UUID merchant) {
    if (!"ACTIVE".equals(payments.merchantStatus(merchant)))
      throw new ApiProblem(403, "MERCHANT_SUSPENDED");
  }

  private void record(Payment payment) {
    payments.appendEvent(payment.getId(), payment.getSequence(), payment.getStatus().name());
  }
}
