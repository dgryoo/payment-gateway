package com.ryoo.payment_gateway.cancellation.service;

import com.ryoo.payment_gateway.cancellation.repository.MockCardCancellationRepository;
import com.ryoo.payment_gateway.cancellation.service.Cancellations.*;
import com.ryoo.payment_gateway.payment.service.MockCardIssuer.Mode;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class CardRefunds {
  private final MockCardCancellationRepository cardRefunds;

  private final Mode mode;
  private final Cancellations cancellations;

  public CardRefunds(
      MockCardCancellationRepository cardRefunds,
      @Value("${pg.mock.cancel-mode:${pg.mock.mode:APPROVE}}") Mode mode,
      Cancellations cancellations) {
    this.cardRefunds = cardRefunds;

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
    return cardRefunds.outcome(id).map(State::valueOf);
  }

  private State submit(Entry e) {
    if (mode == Mode.TIMEOUT_BEFORE_COMMIT) return State.UNKNOWN;
    cardRefunds.submit(
        e.cancellationId(),
        e.paymentId(),
        e.amount(),
        mode == Mode.DECLINE ? "REJECTED" : "SUCCEEDED",
        mode == Mode.DELAY ? 3 : 0);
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
