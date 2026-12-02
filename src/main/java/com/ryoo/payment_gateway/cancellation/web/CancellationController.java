package com.ryoo.payment_gateway.cancellation.web;

import com.ryoo.payment_gateway.api.ApiProblem;
import com.ryoo.payment_gateway.auth.MerchantEndpoint;
import com.ryoo.payment_gateway.cancellation.service.*;
import com.ryoo.payment_gateway.cancellation.service.Cancellations.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;

@RestController
@MerchantEndpoint
@RequestMapping("/v1/payments/{payment}")
class CancellationController {
  record Request(@NotNull Mode mode, JsonNode amount) {}

  private final Cancellations storage;
  private final CardRefunds refunds;

  CancellationController(Cancellations storage, CardRefunds refunds) {
    this.storage = storage;
    this.refunds = refunds;
  }

  @PostMapping("/cancellations")
  ResponseEntity<Entry> cancel(
      @RequestAttribute UUID merchantId,
      @PathVariable UUID payment,
      @RequestHeader("Idempotency-Key") @Pattern(regexp = "[!-~]{1,128}") String key,
      @Valid @RequestBody Request input) {
    Long amount = null;
    if (input.mode() == Mode.PARTIAL) {
      JsonNode n = input.amount();
      if (n == null || !n.isIntegralNumber() || !n.canConvertToLong() || n.longValue() <= 0)
        throw new ApiProblem(400, "INVALID_AMOUNT");
      amount = n.longValue();
    } else if (input.amount() != null && !input.amount().isNull())
      throw new ApiProblem(400, "FULL_AMOUNT_NOT_ALLOWED");
    Entry entry = refunds.cancel(merchantId, payment, key, input.mode(), amount);
    int status =
        switch (entry.status()) {
          case SUCCEEDED -> 201;
          case REJECTED -> 422;
          default -> 202;
        };
    return ResponseEntity.status(status).body(entry);
  }

  @GetMapping("/cancellations/{id}")
  Entry find(@RequestAttribute UUID merchantId, @PathVariable UUID payment, @PathVariable UUID id) {
    return storage.get(merchantId, payment, id);
  }

  @GetMapping("/events")
  History history(
      @RequestAttribute UUID merchantId,
      @PathVariable UUID payment,
      @RequestParam(defaultValue = "0") @Min(0) long afterSequence,
      @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit) {
    return storage.history(merchantId, payment, afterSequence, limit);
  }
}
