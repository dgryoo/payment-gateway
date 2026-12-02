package com.ryoo.payment_gateway.payment.service;

import com.ryoo.payment_gateway.payment.domain.Payment.Status;
import com.ryoo.payment_gateway.payment.repository.MockCardApprovalQueries;
import com.ryoo.payment_gateway.payment.repository.MockCardApprovalRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class MockCardIssuer {
  public enum Mode {
    APPROVE,
    DECLINE,
    DELAY,
    TIMEOUT_AFTER_COMMIT,
    TIMEOUT_BEFORE_COMMIT
  }

  private final MockCardApprovalRepository commands;
  private final MockCardApprovalQueries queries;

  private final Mode mode;

  public MockCardIssuer(
      MockCardApprovalRepository commands,
      MockCardApprovalQueries queries,
      @Value("${pg.mock.mode:APPROVE}") Mode mode) {
    this.commands = commands;
    this.queries = queries;

    this.mode = mode;
  }

  // The issuer commits independently; a repeated reference has only one financial effect.
  public Status submit(UUID reference, long amount) {
    if (mode == Mode.TIMEOUT_BEFORE_COMMIT) return Status.UNKNOWN;
    String outcome = mode == Mode.DECLINE ? "DECLINED" : "APPROVED";
    int delaySeconds = mode == Mode.DELAY ? 3 : 0;
    commands.submit(reference, amount, outcome, delaySeconds);
    if (mode == Mode.TIMEOUT_AFTER_COMMIT) return Status.UNKNOWN;
    return lookup(reference).orElse(Status.UNKNOWN);
  }

  // Empty means the issuer has no record. UNKNOWN means it has accepted the request.
  public Optional<Status> lookup(UUID reference) {
    return queries.outcome(reference).map(Status::valueOf);
  }
}
