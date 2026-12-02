package com.ryoo.payment_gateway.payment.service;

import com.ryoo.payment_gateway.payment.domain.Payment.Status;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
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

  private final JdbcTemplate jdbc;
  private final Mode mode;

  public MockCardIssuer(JdbcTemplate jdbc, @Value("${pg.mock.mode:APPROVE}") Mode mode) {
    this.jdbc = jdbc;
    this.mode = mode;
  }

  // The issuer commits independently; a repeated reference has only one financial effect.
  public Status submit(UUID reference, long amount) {
    if (mode == Mode.TIMEOUT_BEFORE_COMMIT) return Status.UNKNOWN;
    String outcome = mode == Mode.DECLINE ? "DECLINED" : "APPROVED";
    int delaySeconds = mode == Mode.DELAY ? 3 : 0;
    jdbc.update(
        """
      insert into mock_card_approval(reference,amount,outcome,visible_at)
      values (?,?,?,now() + ? * interval '1 second') on conflict (reference) do nothing
      """,
        reference,
        amount,
        outcome,
        delaySeconds);
    if (mode == Mode.TIMEOUT_AFTER_COMMIT) return Status.UNKNOWN;
    return lookup(reference).orElse(Status.UNKNOWN);
  }

  // Empty means the issuer has no record. UNKNOWN means it has accepted the request.
  public Optional<Status> lookup(UUID reference) {
    return jdbc
        .query(
            """
      select case when visible_at <= now() then outcome else 'UNKNOWN' end
      from mock_card_approval where reference = ?
      """,
            (rs, row) -> Status.valueOf(rs.getString(1)),
            reference)
        .stream()
        .findFirst();
  }
}
