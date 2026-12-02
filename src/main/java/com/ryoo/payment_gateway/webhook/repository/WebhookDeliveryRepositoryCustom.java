package com.ryoo.payment_gateway.webhook.repository;

import com.ryoo.payment_gateway.webhook.service.WebhookDeliveries.DeliveryStatus;
import com.ryoo.payment_gateway.webhook.service.WebhookDeliveries.Work;
import java.util.Optional;
import java.util.UUID;

public interface WebhookDeliveryRepositoryCustom {
  Optional<Work> claimed(UUID token);

  Optional<DeliveryStatus> status(UUID merchant, UUID id);
}
