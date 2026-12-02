package com.ryoo.payment_gateway.settlement.service;

import com.ryoo.payment_gateway.api.ApiProblem;
import com.ryoo.payment_gateway.merchant.repository.MerchantQueries;
import com.ryoo.payment_gateway.settlement.repository.*;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Settlements {
  public record Rule(
      UUID feeRuleId, BigDecimal rate, OffsetDateTime effectiveFrom, boolean refundFee) {}

  public record Summary(
      UUID settlementId,
      OffsetDateTime periodStart,
      OffsetDateTime periodEnd,
      long gross,
      long fee,
      long net) {}

  public record Item(
      UUID eventId, UUID paymentId, UUID ruleId, BigDecimal rate, long gross, long fee) {}

  public record Statement(Summary summary, List<Item> items, UUID nextCursor) {}

  public record Page(List<Summary> items, OffsetDateTime nextCursor) {}

  private final SettlementRepository commands;
  private final SettlementQueries queries;
  private final MerchantQueries merchants;

  public Settlements(
      SettlementRepository commands, SettlementQueries queries, MerchantQueries merchants) {
    this.commands = commands;
    this.queries = queries;
    this.merchants = merchants;
  }

  private void lockMerchant(UUID merchant) {
    merchants
        .lock(merchant, LockModeType.PESSIMISTIC_WRITE)
        .orElseThrow(() -> new ApiProblem(404, "MERCHANT_NOT_FOUND"));
  }

  @Transactional
  public Rule rule(UUID merchant, BigDecimal rate, OffsetDateTime from, boolean refundFee) {
    lockMerchant(merchant);
    if (queries.closedAfter(merchant, from)) throw new ApiProblem(409, "PERIOD_ALREADY_CLOSED");
    var rule = new Rule(UUID.randomUUID(), rate, from, refundFee);
    if (commands.addRule(rule.feeRuleId(), merchant, rate, from, refundFee) == 0)
      throw new ApiProblem(409, "FEE_RULE_EXISTS");
    return rule;
  }

  @Transactional
  public Summary close(UUID merchant, OffsetDateTime start, OffsetDateTime end) {
    start = start.truncatedTo(java.time.temporal.ChronoUnit.MICROS);
    end = end.truncatedTo(java.time.temporal.ChronoUnit.MICROS);
    if (!start.isBefore(end) || end.isAfter(OffsetDateTime.now()))
      throw new ApiProblem(400, "INVALID_PERIOD");
    lockMerchant(merchant);
    var existing = queries.byPeriod(merchant, start, end);
    if (existing.isPresent()) return summary(merchant, existing.get());
    var previous = queries.lastEnd(merchant);
    if (previous.isPresent() && !previous.get().isEqual(start))
      throw new ApiProblem(409, "PERIOD_MUST_BE_CONTIGUOUS");
    if (previous.isEmpty() && queries.earlierEvents(merchant, start))
      throw new ApiProblem(409, "EARLIER_UNSETTLED_EVENTS");
    UUID id = UUID.randomUUID();
    commands.open(id, merchant, start, end);
    boolean missing = commands.bookAndCheckMissingRules(merchant, end, id);
    if (missing) throw new ApiProblem(409, "MISSING_FEE_RULE");
    return summary(merchant, id);
  }

  public Summary summary(UUID merchant, UUID id) {
    return queries
        .summary(merchant, id)
        .orElseThrow(() -> new ApiProblem(404, "SETTLEMENT_NOT_FOUND"));
  }

  public Page list(UUID merchant, OffsetDateTime before, int limit) {
    var rows = queries.list(merchant, before, limit + 1);
    return rows.size() > limit
        ? new Page(rows.subList(0, limit), rows.get(limit - 1).periodEnd())
        : new Page(rows, null);
  }

  public Statement detail(UUID merchant, UUID id, UUID after, int limit) {
    Summary header = summary(merchant, id);
    var items = queries.items(id, after, limit + 1);
    return items.size() > limit
        ? new Statement(header, items.subList(0, limit), items.get(limit - 1).eventId())
        : new Statement(header, items, null);
  }
}
