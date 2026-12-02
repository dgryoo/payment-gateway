package com.ryoo.payment_gateway.payment.service;

import com.ryoo.payment_gateway.payment.repository.PaymentEventRepository;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class PaymentEvents {
  private final PaymentEventRepository events;

  public PaymentEvents(PaymentEventRepository events) {
    this.events = events;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void record(UUID payment, long sequence, String status, UUID cancellation, long delta) {
    events.append(payment, sequence, status, cancellation, delta);
    if (Set.of("APPROVED", "DECLINED", "SUCCEEDED", "REJECTED").contains(status))
      events.enqueue(payment, sequence);
  }
}
