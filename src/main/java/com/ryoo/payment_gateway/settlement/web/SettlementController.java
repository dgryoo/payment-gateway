package com.ryoo.payment_gateway.settlement.web;

import com.ryoo.payment_gateway.auth.MerchantEndpoint;
import com.ryoo.payment_gateway.settlement.service.Settlements;
import jakarta.validation.constraints.*;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
@MerchantEndpoint
@RequestMapping("/v1/settlements")
class SettlementController {
  private final Settlements settlements;

  SettlementController(Settlements settlements) {
    this.settlements = settlements;
  }

  @GetMapping
  Settlements.Page list(
      @RequestAttribute UUID merchantId,
      @RequestParam(required = false) OffsetDateTime before,
      @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit) {
    return settlements.list(merchantId, before, limit);
  }

  @GetMapping("/{id}")
  Settlements.Statement detail(
      @RequestAttribute UUID merchantId,
      @PathVariable UUID id,
      @RequestParam(required = false) UUID after,
      @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit) {
    return settlements.detail(merchantId, id, after, limit);
  }
}
