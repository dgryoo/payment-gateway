package com.ryoo.payment_gateway.webhook.web;

import com.ryoo.payment_gateway.auth.AdminEndpoint;
import com.ryoo.payment_gateway.webhook.service.WebhookDeliveries;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
@AdminEndpoint
@RequestMapping("/v1/admin/merchants/{merchant}/deliveries/{event}")
class WebhookAdminController {
  private final WebhookDeliveries deliveries;

  WebhookAdminController(WebhookDeliveries deliveries) {
    this.deliveries = deliveries;
  }

  @GetMapping
  WebhookDeliveries.DeliveryStatus status(@PathVariable UUID merchant, @PathVariable UUID event) {
    return deliveries.status(merchant, event);
  }

  @PostMapping("/retry")
  WebhookDeliveries.DeliveryStatus retry(@PathVariable UUID merchant, @PathVariable UUID event) {
    return deliveries.redrive(merchant, event);
  }
}
