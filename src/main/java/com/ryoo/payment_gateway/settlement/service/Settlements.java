package com.ryoo.payment_gateway.settlement.service;

import com.ryoo.payment_gateway.api.ApiProblem;
import com.ryoo.payment_gateway.merchant.repository.MerchantRepository;
import com.ryoo.payment_gateway.settlement.repository.*;
import com.ryoo.payment_gateway.settlement.repository.FeeRuleRepository;
import com.ryoo.payment_gateway.settlement.repository.SettlementItemRepository;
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

  private final FeeRuleRepository feeRules;
  private final SettlementItemRepository items;
  private final SettlementRepository settlements;
  private final MerchantRepository merchants;

  public Settlements(
      SettlementItemRepository items,
      FeeRuleRepository feeRules,
      SettlementRepository settlements,
      MerchantRepository merchants) {
    this.items = items;
    this.feeRules = feeRules;
    this.settlements = settlements;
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
    if (settlements.closedAfter(merchant, from)) throw new ApiProblem(409, "PERIOD_ALREADY_CLOSED");
    var rule = new Rule(UUID.randomUUID(), rate, from, refundFee);
    if (feeRules.addRule(rule.feeRuleId(), merchant, rate, from, refundFee) == 0)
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
    var existing = settlements.byPeriod(merchant, start, end);
    if (existing.isPresent()) return summary(merchant, existing.get());
    var previous = settlements.lastEnd(merchant);
    if (previous.isPresent() && !previous.get().isEqual(start))
      throw new ApiProblem(409, "PERIOD_MUST_BE_CONTIGUOUS");
    if (previous.isEmpty() && settlements.earlierEvents(merchant, start))
      throw new ApiProblem(409, "EARLIER_UNSETTLED_EVENTS");
    UUID id = UUID.randomUUID();
    settlements.open(id, merchant, start, end);
    boolean missing = this.items.bookAndCheckMissingRules(merchant, end, id);
    if (missing) throw new ApiProblem(409, "MISSING_FEE_RULE");
    return summary(merchant, id);
  }

  public Summary summary(UUID merchant, UUID id) {
    return settlements
        .summary(merchant, id)
        .orElseThrow(() -> new ApiProblem(404, "SETTLEMENT_NOT_FOUND"));
  }

  public Page list(UUID merchant, OffsetDateTime before, int limit) {
    var rows = settlements.list(merchant, before, limit + 1);
    return rows.size() > limit
        ? new Page(rows.subList(0, limit), rows.get(limit - 1).periodEnd())
        : new Page(rows, null);
  }

  public Statement detail(UUID merchant, UUID id, UUID after, int limit) {
    Summary header = summary(merchant, id);
    var items = this.items.items(id, after, limit + 1);
    return items.size() > limit
        ? new Statement(header, items.subList(0, limit), items.get(limit - 1).eventId())
        : new Statement(header, items, null);
  }
}
