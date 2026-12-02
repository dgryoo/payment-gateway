package com.ryoo.payment_gateway.webhook.service;

import com.ryoo.payment_gateway.webhook.repository.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DeliveryClaims {
  private final WebhookRepository commands;
  private final WebhookQueries queries;

  public DeliveryClaims(WebhookRepository commands, WebhookQueries queries) {
    this.commands = commands;
    this.queries = queries;
  }

  @Transactional
  public Optional<WebhookDeliveries.Work> claim(UUID merchant) {
    UUID token = UUID.randomUUID();
    if (commands.claim(merchant, token) == 0) return Optional.empty();
    return Optional.of(queries.claimed(token).orElseThrow());
  }
}
