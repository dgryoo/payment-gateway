package com.ryoo.payment_gateway.payment.repository;

import com.ryoo.payment_gateway.payment.domain.PaymentHistoryEntry;
import java.util.List;
import java.util.UUID;

public interface PaymentEventRepositoryCustom {
  List<PaymentHistoryEntry> history(UUID payment, long after, int limit);
}
