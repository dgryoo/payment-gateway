package com.ryoo.payment_gateway.webhook.web;

import com.ryoo.payment_gateway.auth.MerchantEndpoint;
import com.ryoo.payment_gateway.webhook.service.WebhookDeliveries;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@MerchantEndpoint
@RestController
@RequestMapping("/v1/merchant/webhook")
class WebhookController {
  record Endpoint(@NotBlank @Size(max = 2048) String url) {}

  private final WebhookDeliveries deliveries;

  WebhookController(WebhookDeliveries deliveries) {
    this.deliveries = deliveries;
  }

  @PutMapping
  Endpoint register(@RequestAttribute UUID merchantId, @Valid @RequestBody Endpoint input) {
    return new Endpoint(deliveries.subscribe(merchantId, input.url()));
  }
}
