package com.ryoo.payment_gateway.webhook.repository;

import com.ryoo.payment_gateway.webhook.domain.WebhookSubscription;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface WebhookSubscriptionRepository
    extends JpaRepository<WebhookSubscription, UUID>, WebhookSubscriptionRepositoryCustom {
  @Modifying
  @Transactional
  @Query(
      value =
          """
          insert into webhook_subscription(merchant_id,url)
          values(:merchant,:url)
          on conflict(merchant_id) do update
          set url=excluded.url
          """,
      nativeQuery = true)
  void subscribe(UUID merchant, String url);
}
