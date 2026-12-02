package com.ryoo.payment_gateway;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.ryoo.payment_gateway.cancellation.repository.MockCardCancellationQueries;
import com.ryoo.payment_gateway.cancellation.repository.MockCardCancellationRepository;
import com.ryoo.payment_gateway.cancellation.service.*;
import com.ryoo.payment_gateway.payment.service.MockCardIssuer;
import com.ryoo.payment_gateway.webhook.service.*;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(
    properties = {
      "pg.merchant.id=00000000-0000-4000-a000-000000000003",
      "pg.merchant.key=shop-test",
      "pg.admin.token=admin-test",
      "pg.webhook.host=shop.example",
      "pg.webhook.secret=sign-test",
      "pg.webhook.poll-ms=3600000",
      "pg.reconcile-ms=3600000"
    })
@ActiveProfiles("test")
@Tag("integration")
@Import(PaymentGatewayApplicationTests.Infrastructure.class)
class PostPaymentTests {
  static final UUID M = UUID.fromString("00000000-0000-4000-a000-000000000003");
  static final String ADMIN = "/v1/admin/merchants/" + M;
  static final String SHOP = "Bearer shop-test", OPERATOR = "Bearer admin-test";
  @Autowired JdbcTemplate jdbc;
  @Autowired MockCardCancellationRepository cardCommands;
  @Autowired MockCardCancellationQueries cardQueries;

  @Autowired Cancellations cancellations;
  @Autowired WebhookDeliveries deliveries;
  @MockitoSpyBean WebhookTransport transport;
  @Autowired ObjectMapper mapper;
  MockMvc mvc;

  @BeforeEach
  void setup(@Autowired WebApplicationContext context) {
    mvc = MockMvcBuilders.webAppContextSetup(context).build();
    jdbc.execute("truncate merchant,mock_card_approval cascade");
    jdbc.update("insert into merchant(id,name,status) values(?,'shop','ACTIVE')", M);
  }

  ResultActions command(String path, String auth, String key, String json) throws Exception {
    return mvc.perform(
        post(path)
            .header("Authorization", auth)
            .header("Idempotency-Key", key)
            .contentType("application/json")
            .content(json));
  }

  String field(ResultActions r, String name) throws Exception {
    return mapper
        .readTree(r.andReturn().getResponse().getContentAsByteArray())
        .get(name)
        .asString();
  }

  String approved(long amount) throws Exception {
    var created =
        command(
                "/v1/payments",
                SHOP,
                "create-" + UUID.randomUUID(),
                "{\"currency\":\"KRW\",\"amount\":" + amount + "}")
            .andExpect(status().isCreated());
    String path = "/v1/payments/" + field(created, "paymentId");
    command(path + "/approvals", SHOP, "approve", "{\"paymentToken\":\"mock-card\"}")
        .andExpect(status().isOk());
    return path;
  }

  ResultActions cancel(String path, String key, String body) throws Exception {
    return command(path + "/cancellations", SHOP, key, body);
  }

  ResultActions read(String path) throws Exception {
    return mvc.perform(get(path).header("Authorization", SHOP));
  }

  void fee() throws Exception {
    command(
            ADMIN + "/fee-rules",
            OPERATOR,
            "fee",
            "{\"rate\":0.035,\"effectiveFrom\":\"2020-01-01T00:00:00Z\",\"refundFee\":true}")
        .andExpect(status().isCreated());
  }

  ResultActions close(String start, String end) throws Exception {
    return command(
        ADMIN + "/settlements",
        OPERATOR,
        "close",
        "{\"periodStart\":\"" + start + "\",\"periodEnd\":\"" + end + "\"}");
  }

  @Test
  void refundsAndSettlementBalanceAcrossPeriods() throws Exception {
    fee();
    String path = approved(101);
    String boundary =
        OffsetDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS).toString();
    String start = "2020-01-01T00:00:00Z";
    var first =
        close(start, boundary)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.gross").value(101))
            .andExpect(jsonPath("$.fee").value(4));
    String firstId = field(first, "settlementId");
    close(start, boundary).andExpect(jsonPath("$.settlementId").value(firstId));
    var partial =
        cancel(path, "part", "{\"mode\":\"PARTIAL\",\"amount\":30}")
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("SUCCEEDED"));
    String cid = field(partial, "cancellationId");
    cancel(path, "part", "{\"mode\":\"PARTIAL\",\"amount\":30}")
        .andExpect(jsonPath("$.cancellationId").value(cid));
    cancel(path, "part", "{\"mode\":\"PARTIAL\",\"amount\":31}").andExpect(status().isConflict());
    read(path + "/cancellations/" + cid).andExpect(jsonPath("$.amount").value(30));
    read(path)
        .andExpect(jsonPath("$.status").value("PARTIALLY_CANCELED"))
        .andExpect(jsonPath("$.cancelableAmount").value(71));
    cancel(path, "rest", "{\"mode\":\"FULL\"}")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.amount").value(71));
    read(path)
        .andExpect(jsonPath("$.status").value("CANCELED"))
        .andExpect(jsonPath("$.canceledAmount").value(101));
    command(path + "/approvals", SHOP, "approve", "{\"paymentToken\":\"mock-card\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("APPROVED"))
        .andExpect(jsonPath("$.canceledAmount").value(0));
    read(path + "/events?afterSequence=3&limit=1")
        .andExpect(jsonPath("$.items[0].status").value("PROCESSING"))
        .andExpect(jsonPath("$.nextCursor").value(4));
    var finalPeriod =
        close(boundary, OffsetDateTime.now().toString())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.gross").value(-101))
            .andExpect(jsonPath("$.fee").value(-4))
            .andExpect(jsonPath("$.net").value(-97));
    read("/v1/settlements/" + field(finalPeriod, "settlementId") + "?limit=1")
        .andExpect(jsonPath("$.items.length()").value(1))
        .andExpect(jsonPath("$.nextCursor").isString());
    read("/v1/settlements?limit=1")
        .andExpect(jsonPath("$.items.length()").value(1))
        .andExpect(jsonPath("$.nextCursor").isString());
  }

  @Test
  void uncertainRefundBlocksCompetitionAndCanRecover() throws Exception {
    String path = approved(100);
    UUID payment = UUID.fromString(path.substring(path.lastIndexOf('/') + 1));
    var simulated =
        new CardRefunds(
            cardCommands, cardQueries, MockCardIssuer.Mode.TIMEOUT_AFTER_COMMIT, cancellations);
    var pending = simulated.cancel(M, payment, "refund", Cancellations.Mode.PARTIAL, 60L);
    assertThat(pending.status()).isEqualTo(Cancellations.State.UNKNOWN);
    cancel(path, "competing", "{\"mode\":\"FULL\"}").andExpect(status().isConflict());
    read(path).andExpect(jsonPath("$.cancelableAmount").value(100));
    jdbc.update("update cancellation set updated_at=now()-interval '2 seconds'");
    simulated.reconcile();
    read(path).andExpect(jsonPath("$.cancelableAmount").value(40));
    new CardRefunds(cardCommands, cardQueries, MockCardIssuer.Mode.DECLINE, cancellations)
        .cancel(M, payment, "decline", Cancellations.Mode.FULL, null);
    read(path).andExpect(jsonPath("$.cancelableAmount").value(40));
  }

  @Test
  void concurrentPartialRefundsCannotExceedApproval() throws Exception {
    String path = approved(100);
    var gate = new CyclicBarrier(2);
    Callable<Integer> request =
        () -> {
          gate.await(5, TimeUnit.SECONDS);
          return cancel(path, UUID.randomUUID().toString(), "{\"mode\":\"PARTIAL\",\"amount\":70}")
              .andReturn()
              .getResponse()
              .getStatus();
        };
    try (var pool = Executors.newFixedThreadPool(2)) {
      var a = pool.submit(request);
      var b = pool.submit(request);
      assertThat(List.of(a.get(8, TimeUnit.SECONDS), b.get(8, TimeUnit.SECONDS)))
          .containsExactlyInAnyOrder(201, 409);
    }
    read(path).andExpect(jsonPath("$.canceledAmount").value(70));
  }

  @Test
  void webhookRetriesAnImmutableSignedEvent() throws Exception {
    mvc.perform(
            put("/v1/merchant/webhook")
                .header("Authorization", SHOP)
                .contentType("application/json")
                .content("{\"url\":\"https://shop.example/results\"}"))
        .andExpect(status().isOk());
    String path = approved(100);
    doReturn(503, 204).when(transport).send(eq("https://shop.example/results"), anyString());
    deliveries.deliver();
    String payload =
        jdbc.queryForObject(
            "select payload from webhook_delivery where state='PENDING' and attempts=1",
            String.class);
    assertThat(mapper.readTree(payload).get("type").asString()).isEqualTo("PAYMENT_APPROVED");
    jdbc.update("update webhook_delivery set next_attempt=now()");
    deliveries.deliver();
    verify(transport, times(2)).send("https://shop.example/results", payload);
    assertThat(jdbc.queryForObject("select state from webhook_delivery", String.class))
        .isEqualTo("DELIVERED");
    cancel(path, "full", "{\"mode\":\"FULL\"}").andExpect(status().isCreated());
    assertThat(jdbc.queryForObject("select count(*) from webhook_delivery", Integer.class))
        .isEqualTo(2);
    mvc.perform(
            put("/v1/merchant/webhook")
                .header("Authorization", SHOP)
                .contentType("application/json")
                .content("{\"url\":\"http://localhost/test\"}"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void deliveryLeaseAndExhaustionCanBeRecovered() throws Exception {
    mvc.perform(
            put("/v1/merchant/webhook")
                .header("Authorization", SHOP)
                .contentType("application/json")
                .content("{\"url\":\"https://shop.example/results\"}"))
        .andExpect(status().isOk());
    approved(500);
    UUID event = jdbc.queryForObject("select event_id from webhook_delivery", UUID.class);
    jdbc.update(
        "update webhook_delivery set state='SENDING',attempts=1,lease_token=gen_random_uuid(),next_attempt=now()-interval '1 minute'");
    doReturn(400, 204).when(transport).send(anyString(), anyString());
    deliveries.deliver();
    String path = ADMIN + "/deliveries/" + event;
    mvc.perform(get(path).header("Authorization", OPERATOR))
        .andExpect(jsonPath("$.state").value("EXHAUSTED"))
        .andExpect(jsonPath("$.lastHttpStatus").value(400));
    command(path + "/retry", OPERATOR, "retry", "{}")
        .andExpect(jsonPath("$.state").value("PENDING"));
    deliveries.deliver();
    mvc.perform(get(path).header("Authorization", OPERATOR))
        .andExpect(jsonPath("$.state").value("DELIVERED"));
    command(path + "/retry", SHOP, "retry", "{}").andExpect(status().isUnauthorized());
  }

  @Test
  void simultaneousClosuresBookEachEventOnce() throws Exception {
    fee();
    approved(10000);
    String end = OffsetDateTime.now().toString();
    var barrier = new CyclicBarrier(2);
    Callable<String> closeOnce =
        () -> {
          barrier.await(5, TimeUnit.SECONDS);
          return field(
              close("2020-01-01T00:00:00Z", end).andExpect(status().isOk()), "settlementId");
        };
    try (var pool = Executors.newFixedThreadPool(2)) {
      var a = pool.submit(closeOnce);
      var b = pool.submit(closeOnce);
      assertThat(a.get(8, TimeUnit.SECONDS)).isEqualTo(b.get(8, TimeUnit.SECONDS));
    }
    assertThat(jdbc.queryForObject("select count(*) from settlement_item", Integer.class))
        .isEqualTo(1);
  }

  @Test
  void measuresDistinctAndRepeatedRequestsOnIsolatedDatabase() throws Exception {
    int count = 64;
    for (boolean replay : new boolean[] {false, true}) {
      String prefix = UUID.randomUUID().toString();
      List<Callable<Long>> requests = new ArrayList<>();
      for (int i = 0; i < count; i++) {
        String key = replay ? prefix : prefix + i;
        requests.add(
            () -> {
              long start = System.nanoTime();
              command("/v1/payments", SHOP, key, "{\"amount\":1,\"currency\":\"KRW\"}")
                  .andExpect(status().isCreated());
              return System.nanoTime() - start;
            });
      }
      long start = System.nanoTime();
      try (var pool = Executors.newFixedThreadPool(8)) {
        var results = pool.invokeAll(requests, 30, TimeUnit.SECONDS);
        List<Long> elapsed = new ArrayList<>();
        for (var result : results) elapsed.add(result.get());
        Collections.sort(elapsed);
        System.out.printf(
            Locale.ROOT,
            "create replay=%s requests=%d concurrency=8 throughput=%.1f/s p95=%.2fms p99=%.2fms%n",
            replay,
            count,
            count * 1e9 / (System.nanoTime() - start),
            elapsed.get((int) Math.ceil(count * .95) - 1) / 1e6,
            elapsed.get((int) Math.ceil(count * .99) - 1) / 1e6);
      }
      assertThat(
              jdbc.queryForObject(
                  "select count(*) from payment where create_key like ?",
                  Integer.class,
                  prefix + "%"))
          .isEqualTo(replay ? 1 : count);
    }
  }

  @Test
  void merchantSuspensionAndAuthorizationBoundaries() throws Exception {
    String path = approved(100);
    mvc.perform(
            patch(ADMIN)
                .header("Authorization", OPERATOR)
                .contentType("application/json")
                .content("{\"status\":\"SUSPENDED\"}"))
        .andExpect(status().isOk());
    command("/v1/payments", SHOP, "second", "{\"amount\":1,\"currency\":\"KRW\"}")
        .andExpect(status().isForbidden());
    cancel(path, "refund", "{\"mode\":\"FULL\"}").andExpect(status().isCreated());
    mvc.perform(get(path + "/events")).andExpect(status().isUnauthorized());
    command(ADMIN + "/settlements", SHOP, "close", "{}").andExpect(status().isUnauthorized());
    read("/v1/settlements/" + UUID.randomUUID()).andExpect(status().isNotFound());
    close("2020-01-01T00:00:00Z", OffsetDateTime.now().toString()).andExpect(status().isConflict());
    assertThat(jdbc.queryForObject("select count(*) from settlement", Integer.class)).isZero();
  }
}
