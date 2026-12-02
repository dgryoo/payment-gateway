package com.ryoo.payment_gateway.cancellation.service;

import com.ryoo.payment_gateway.api.ApiProblem;
import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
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

  private record Balance(long amount, long canceledAmount, String status) {}

  private static final String SELECT =
      "select id as cancellation_id,payment_id,mode,amount,status from cancellation ";
  private final JdbcClient db;

  public Cancellations(JdbcClient db) {
    this.db = db;
  }

  private Balance lock(UUID merchant, UUID payment) {
    return db.sql(
            "select amount,canceled_amount,status from payment where merchant_id=? and id=? for update")
        .params(merchant, payment)
        .query(Balance.class)
        .optional()
        .orElseThrow(() -> new ApiProblem(404, "PAYMENT_NOT_FOUND"));
  }

  public Claim claim(UUID merchant, UUID payment, String key, Mode mode, Long amount) {
    Balance balance = lock(merchant, payment);
    var previous =
        db.sql(SELECT + "where merchant_id=? and request_key=?")
            .params(merchant, key)
            .query(Entry.class)
            .optional();
    if (previous.isPresent()) {
      Entry e = previous.get();
      if (!payment.equals(e.paymentId())
          || mode != e.mode()
          || (mode == Mode.PARTIAL && amount != e.amount()))
        throw new ApiProblem(409, "IDEMPOTENCY_CONFLICT");
      return new Claim(e, false);
    }
    if (!Set.of("APPROVED", "PARTIALLY_CANCELED").contains(balance.status()))
      throw new ApiProblem(409, "PAYMENT_NOT_CANCELABLE");
    long available = balance.amount() - balance.canceledAmount();
    long refund = mode == Mode.FULL ? available : amount;
    if (refund < 1 || refund > available) throw new ApiProblem(409, "INSUFFICIENT_BALANCE");
    UUID id = UUID.randomUUID();
    int inserted =
        db.sql(
                """
      insert into cancellation(id,payment_id,merchant_id,request_key,mode,amount,status)
      values (?,?,?,?,?,?,'PROCESSING') on conflict do nothing
      """)
            .params(id, payment, merchant, key, mode.name(), refund)
            .update();
    if (inserted != 1) throw new ApiProblem(409, "CANCELLATION_CONFLICT");
    Entry entry = new Entry(id, payment, mode, refund, State.PROCESSING);
    event(entry, State.PROCESSING);
    return new Claim(entry, true);
  }

  public Entry finish(Entry submitted, State result) {
    UUID payment = submitted.paymentId();
    db.sql("select id from payment where id=? for update")
        .param(payment)
        .query(UUID.class)
        .single();
    Entry current =
        db.sql(SELECT + "where id=?").param(submitted.cancellationId()).query(Entry.class).single();
    if (!current.pending()) return current;
    db.sql("update cancellation set status=?, updated_at=clock_timestamp() where id=?")
        .params(result.name(), current.cancellationId())
        .update();
    if (result != current.status()) event(current, result);
    return new Entry(current.cancellationId(), payment, current.mode(), current.amount(), result);
  }

  private void event(Entry e, State state) {
    long refund = state == State.SUCCEEDED ? e.amount() : 0;
    long seq =
        db.sql(
                """
      update payment set sequence=sequence+1,updated_at=now(),canceled_amount=canceled_amount+?,
        status=case when ?=0 then status when canceled_amount+?=amount then 'CANCELED' else 'PARTIALLY_CANCELED' end
      where id=? returning sequence
      """)
            .params(refund, refund, refund, e.paymentId())
            .query(Long.class)
            .single();
    db.sql(
            "insert into payment_event(payment_id,sequence,status,cancellation_id,amount_delta) values (?,?,?,?,?)")
        .params(e.paymentId(), seq, state.name(), e.cancellationId(), -refund)
        .update();
  }

  @Transactional(readOnly = true)
  public Entry get(UUID merchant, UUID payment, UUID id) {
    return db.sql(SELECT + "where id=? and payment_id=? and merchant_id=?")
        .params(id, payment, merchant)
        .query(Entry.class)
        .optional()
        .orElseThrow(() -> new ApiProblem(404, "CANCELLATION_NOT_FOUND"));
  }

  @Transactional(readOnly = true)
  public List<Entry> pending() {
    return db.sql(
            SELECT
                + "where status in ('PROCESSING','UNKNOWN') and updated_at<now()-interval '1 second' order by updated_at limit 100")
        .query(Entry.class)
        .list();
  }

  @Transactional(readOnly = true)
  public History history(UUID merchant, UUID payment, long after, int limit) {
    if (!db.sql("select exists(select 1 from payment where id=? and merchant_id=?)")
        .params(payment, merchant)
        .query(Boolean.class)
        .single()) throw new ApiProblem(404, "PAYMENT_NOT_FOUND");
    var rows =
        db.sql(
                "select event_id,sequence,status,cancellation_id,amount_delta,occurred_at from payment_event where payment_id=? and sequence>? order by sequence limit ?")
            .params(payment, after, limit + 1)
            .query(Event.class)
            .list();
    return rows.size() > limit
        ? new History(rows.subList(0, limit), rows.get(limit - 1).sequence())
        : new History(rows, null);
  }
}
