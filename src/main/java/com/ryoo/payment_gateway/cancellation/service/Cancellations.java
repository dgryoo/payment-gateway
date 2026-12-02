package com.ryoo.payment_gateway.cancellation.service;

import com.ryoo.payment_gateway.api.ApiProblem;
import com.ryoo.payment_gateway.cancellation.repository.*;
import com.ryoo.payment_gateway.payment.domain.Payment;
import com.ryoo.payment_gateway.payment.repository.PaymentQueries;
import com.ryoo.payment_gateway.payment.service.PaymentEvents;
import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class Cancellations {
  public enum Mode {
    FULL,
    PARTIAL
  }

  public enum State {
    PROCESSING,
    UNKNOWN,
    SUCCEEDED,
    REJECTED
  }

  public record Entry(UUID cancellationId, UUID paymentId, Mode mode, long amount, State status) {
    public Entry(UUID id, UUID payment, String mode, long amount, String status) {
      this(id, payment, Mode.valueOf(mode), amount, State.valueOf(status));
    }

    boolean pending() {
      return status == State.PROCESSING || status == State.UNKNOWN;
    }
  }

  public record Claim(Entry entry, boolean fresh) {}

  public record Event(
      UUID eventId,
      long sequence,
      String status,
      UUID cancellationId,
      long amountDelta,
      OffsetDateTime occurredAt) {}

  public record History(List<Event> items, Long nextCursor) {}

  private final PaymentQueries payments;
  private final CancellationQueries queries;
  private final CancellationRepository commands;
  private final PaymentEvents events;

  public Cancellations(
      PaymentQueries payments,
      CancellationQueries queries,
      CancellationRepository commands,
      PaymentEvents events) {
    this.payments = payments;
    this.queries = queries;
    this.commands = commands;
    this.events = events;
  }

  public Claim claim(UUID merchant, UUID payment, String key, Mode mode, Long amount) {
    Payment balance =
        payments
            .lockOwned(payment, merchant)
            .orElseThrow(() -> new ApiProblem(404, "PAYMENT_NOT_FOUND"));
    var previous = queries.byKey(merchant, key);
    if (previous.isPresent()) {
      Entry e = previous.get();
      if (!payment.equals(e.paymentId())
          || mode != e.mode()
          || (mode == Mode.PARTIAL && amount != e.amount()))
        throw new ApiProblem(409, "IDEMPOTENCY_CONFLICT");
      return new Claim(e, false);
    }
    if (!Set.of("APPROVED", "PARTIALLY_CANCELED").contains(balance.getStatus().name()))
      throw new ApiProblem(409, "PAYMENT_NOT_CANCELABLE");
    long available = balance.getAmount() - balance.getCanceledAmount();
    long refund = mode == Mode.FULL ? available : amount;
    if (refund < 1 || refund > available) throw new ApiProblem(409, "INSUFFICIENT_BALANCE");
    UUID id = UUID.randomUUID();
    int inserted = commands.claim(id, payment, merchant, key, mode.name(), refund);
    if (inserted != 1) throw new ApiProblem(409, "CANCELLATION_CONFLICT");
    Entry entry = new Entry(id, payment, mode, refund, State.PROCESSING);
    event(balance, entry, State.PROCESSING);
    return new Claim(entry, true);
  }

  public Entry finish(Entry submitted, State result) {
    UUID payment = submitted.paymentId();
    Payment locked = payments.lock(payment);
    Entry current = queries.byId(submitted.cancellationId()).orElseThrow();
    if (!current.pending()) return current;
    commands.updateStatus(current.cancellationId(), result.name());
    if (result != current.status()) event(locked, current, result);
    return new Entry(current.cancellationId(), payment, current.mode(), current.amount(), result);
  }

  private void event(Payment payment, Entry entry, State state) {
    long refund = state == State.SUCCEEDED ? entry.amount() : 0;
    long sequence = payment.recordCancellation(refund);
    events.record(payment.getId(), sequence, state.name(), entry.cancellationId(), -refund);
  }

  @Transactional(readOnly = true)
  public Entry get(UUID merchant, UUID payment, UUID id) {
    return queries
        .owned(merchant, payment, id)
        .orElseThrow(() -> new ApiProblem(404, "CANCELLATION_NOT_FOUND"));
  }

  @Transactional(readOnly = true)
  public List<Entry> pending() {
    return queries.pending();
  }

  @Transactional(readOnly = true)
  public History history(UUID merchant, UUID payment, long after, int limit) {
    if (payments.owned(payment, merchant).isEmpty()) throw new ApiProblem(404, "PAYMENT_NOT_FOUND");
    var rows = queries.history(payment, after, limit + 1);
    return rows.size() > limit
        ? new History(rows.subList(0, limit), rows.get(limit - 1).sequence())
        : new History(rows, null);
  }
}
