package com.ryoo.payment_gateway.settlement.repository;

import com.ryoo.payment_gateway.settlement.service.Settlements.Item;
import java.util.List;
import java.util.UUID;

public interface SettlementItemRepositoryCustom {
  List<Item> items(UUID id, UUID after, int limit);
}
