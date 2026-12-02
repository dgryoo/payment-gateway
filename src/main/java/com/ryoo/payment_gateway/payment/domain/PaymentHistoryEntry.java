package com.ryoo.payment_gateway.payment.domain;

import java.time.OffsetDateTime;
import java.util.UUID;

public record PaymentHistoryEntry(
    UUID eventId,
    long sequence,
    String status,
    UUID cancellationId,
    long amountDelta,
    OffsetDateTime occurredAt) {}
