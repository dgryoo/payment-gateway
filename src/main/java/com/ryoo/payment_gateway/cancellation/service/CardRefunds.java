package com.ryoo.payment_gateway.cancellation.service;

import com.ryoo.payment_gateway.cancellation.service.Cancellations.*;
import com.ryoo.payment_gateway.payment.service.MockCardIssuer.Mode;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class CardRefunds {
  private final JdbcClient db;
  private final Mode mode;
  private final Cancellations cancellations;

  public CardRefunds(
      JdbcClient db,
      @Value("${pg.mock.cancel-mode:${pg.mock.mode:APPROVE}}") Mode mode,
      Cancellations cancellations) {
    this.db = db;
    this.mode = mode;
    this.cancellations = cancellations;
  }

  public Entry cancel(
      UUID merchant, UUID payment, String key, Cancellations.Mode kind, Long amount) {
    Claim claim = cancellations.claim(merchant, payment, key, kind, amount);
    return claim.fresh()
        ? cancellations.finish(claim.entry(), submit(claim.entry()))
        : claim.entry();
  }

  private Optional<State> lookup(UUID id) {
    return db.sql(
            "select case when visible_at<=now() then outcome else 'UNKNOWN' end from mock_card_cancellation where reference=?")
        .param(id)
        .query(String.class)
        .optional()
        .map(State::valueOf);
  }

  private State submit(Entry e) {
    if (mode == Mode.TIMEOUT_BEFORE_COMMIT) return State.UNKNOWN;
    db.sql(
            """
      insert into mock_card_cancellation(reference,approval_reference,amount,outcome,visible_at)
      values(?,?,?,?,now()+? * interval '1 second') on conflict(reference) do nothing
      """)
        .params(
            e.cancellationId(),
            e.paymentId(),
            e.amount(),
            mode == Mode.DECLINE ? "REJECTED" : "SUCCEEDED",
            mode == Mode.DELAY ? 3 : 0)
        .update();
    return mode == Mode.TIMEOUT_AFTER_COMMIT
        ? State.UNKNOWN
        : lookup(e.cancellationId()).orElseThrow();
  }

  @Scheduled(fixedDelayString = "${pg.reconcile-ms:5000}")
  public void reconcile() {
    for (var e : cancellations.pending())
      cancellations.finish(e, lookup(e.cancellationId()).orElseGet(() -> submit(e)));
  }
}
