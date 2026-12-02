package com.ryoo.payment_gateway.settlement.web;

import com.ryoo.payment_gateway.auth.AdminEndpoint;
import com.ryoo.payment_gateway.settlement.service.Settlements;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@AdminEndpoint
@RequestMapping("/v1/admin/merchants/{merchant}")
class SettlementAdminController {
  record Fee(
      @NotNull @DecimalMin("0") @DecimalMax("1") @Digits(integer = 1, fraction = 8) BigDecimal rate,
      @NotNull OffsetDateTime effectiveFrom,
      @NotNull Boolean refundFee) {}

  record Period(@NotNull OffsetDateTime periodStart, @NotNull OffsetDateTime periodEnd) {}

  private final Settlements settlements;

  SettlementAdminController(Settlements settlements) {
    this.settlements = settlements;
  }

  @PostMapping("/fee-rules")
  @ResponseStatus(HttpStatus.CREATED)
  Settlements.Rule rule(@PathVariable UUID merchant, @RequestBody @Valid Fee fee) {
    return settlements.rule(merchant, fee.rate(), fee.effectiveFrom(), fee.refundFee());
  }

  @PostMapping("/settlements")
  Settlements.Summary close(@PathVariable UUID merchant, @RequestBody @Valid Period period) {
    return settlements.close(merchant, period.periodStart(), period.periodEnd());
  }
}
