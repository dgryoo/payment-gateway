package com.ryoo.payment_gateway.payment.web;

import com.ryoo.payment_gateway.auth.MerchantEndpoint;
import com.ryoo.payment_gateway.payment.domain.Payment;
import com.ryoo.payment_gateway.payment.domain.Payment.Status;
import com.ryoo.payment_gateway.payment.service.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;

@MerchantEndpoint
@RestController
@RequestMapping("/v1/payments")
class PaymentController {
  record Creation(@NotNull JsonNode amount, @NotNull @Pattern(regexp = "KRW") String currency) {}

  record Approval(@NotNull @Pattern(regexp = "mock-[A-Za-z0-9_-]{1,100}") String paymentToken) {}

  record Details(
      UUID paymentId,
      long amount,
      String currency,
      Status status,
      long canceledAmount,
      long cancelableAmount,
      String code) {
    static Details of(Payment p, Status status, long canceled) {
      return new Details(
          p.getId(),
          p.getAmount(),
          "KRW",
          status,
          canceled,
          (status == Status.APPROVED || status == Status.PARTIALLY_CANCELED)
              ? p.getAmount() - canceled
              : 0,
          status == Status.DECLINED ? "CARD_DECLINED" : null);
    }
  }

  private final PaymentTransactions transactions;
  private final PaymentApprovals approvals;

  PaymentController(PaymentTransactions transactions, PaymentApprovals approvals) {
    this.transactions = transactions;
    this.approvals = approvals;
  }

  @PostMapping
  ResponseEntity<Details> create(
      @RequestAttribute UUID merchantId,
      @RequestHeader("Idempotency-Key") @Pattern(regexp = "[!-~]{1,128}") String key,
      @Valid @RequestBody Creation input) {
    JsonNode amount = input.amount();
    if (!amount.isIntegralNumber()
        || !amount.canConvertToLong()
        || amount.longValue() < 1
        || amount.longValue() > 100_000_000) return ResponseEntity.badRequest().build();
    Payment p = transactions.create(merchantId, key, amount.longValue());
    return ResponseEntity.created(URI.create("/v1/payments/" + p.getId()))
        .body(Details.of(p, Status.READY, 0));
  }

  @GetMapping("/{id}")
  ResponseEntity<Details> find(@RequestAttribute UUID merchantId, @PathVariable UUID id) {
    return ResponseEntity.of(
        transactions
            .find(merchantId, id)
            .map(p -> Details.of(p, p.getStatus(), p.getCanceledAmount())));
  }

  @PostMapping("/{id}/approvals")
  ResponseEntity<Details> approve(
      @RequestAttribute UUID merchantId,
      @PathVariable UUID id,
      @RequestHeader("Idempotency-Key") @Pattern(regexp = "[!-~]{1,128}") String key,
      @Valid @RequestBody Approval input) {
    var payment = approvals.approve(merchantId, id, key, input.paymentToken());
    if (payment.isEmpty()) return ResponseEntity.notFound().build();
    Payment p = payment.get();
    int httpStatus =
        switch (p.getStatus()) {
          case APPROVED, PARTIALLY_CANCELED, CANCELED -> 200;
          case DECLINED -> 422;
          case APPROVING, UNKNOWN -> 202;
          default -> throw new IllegalStateException("Unexpected approval state");
        };
    return ResponseEntity.status(httpStatus)
        .body(Details.of(p, httpStatus == 200 ? Status.APPROVED : p.getStatus(), 0));
  }

  record Conflict(String code) {}

  @ExceptionHandler(PaymentConflict.class)
  ResponseEntity<Conflict> conflict(PaymentConflict e) {
    return ResponseEntity.status(409).body(new Conflict(e.getMessage()));
  }
}
