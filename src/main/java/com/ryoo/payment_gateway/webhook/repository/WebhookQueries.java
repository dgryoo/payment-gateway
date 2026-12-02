package com.ryoo.payment_gateway.webhook.repository;

import static com.querydsl.core.types.Projections.constructor;

import com.querydsl.jpa.impl.JPAQueryFactory;
import com.ryoo.payment_gateway.payment.domain.*;
import com.ryoo.payment_gateway.webhook.domain.QWebhookDelivery;
import com.ryoo.payment_gateway.webhook.service.WebhookDeliveries.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class WebhookQueries {
  private final JPAQueryFactory query;

  public WebhookQueries(JPAQueryFactory query) {
    this.query = query;
  }

  private static final QWebhookDelivery d = QWebhookDelivery.webhookDelivery;

  public Optional<Work> claimed(UUID token) {
    return Optional.ofNullable(
        query
            .select(
                constructor(
                    Work.class, d.eventId, d.targetUrl, d.payload, d.attempts, d.leaseToken))
            .from(d)
            .where(d.leaseToken.eq(token))
            .fetchOne());
  }

  public Optional<DeliveryStatus> status(UUID merchant, UUID id) {
    var e = QPaymentEvent.paymentEvent;
    var p = QPayment.payment;
    return Optional.ofNullable(
        query
            .select(
                constructor(
                    DeliveryStatus.class,
                    d.eventId,
                    d.state,
                    d.attempts,
                    d.lastHttpStatus,
                    d.nextAttempt))
            .from(d)
            .join(e)
            .on(e.eventId.eq(d.eventId))
            .join(p)
            .on(p.id.eq(e.paymentId))
            .where(p.merchantId.eq(merchant), d.eventId.eq(id))
            .fetchOne());
  }
}
