package com.ryoo.payment_gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.ryoo.payment_gateway.payment.repository.MockCardApprovalQueries;
import com.ryoo.payment_gateway.payment.repository.MockCardApprovalRepository;
import com.ryoo.payment_gateway.payment.service.*;
import com.ryoo.payment_gateway.payment.service.MockCardIssuer.Mode;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest(
    properties = {
      "pg.merchant.key=test-client",
      "pg.merchant.id=00000000-0000-4000-a000-000000000001",
      "pg.reconcile-ms=3600000"
    })
@Import(PaymentGatewayApplicationTests.Infrastructure.class)
@ActiveProfiles("test")
@Tag("integration")
class PaymentFlowTests {
  static final String PATH = "/v1/payments";
  static final String AUTH = "Bearer test-client";
  static final UUID MERCHANT = UUID.fromString("00000000-0000-4000-a000-000000000001");
  @Autowired JdbcTemplate jdbc;
  @Autowired MockCardApprovalRepository cardCommands;
  @Autowired MockCardApprovalQueries cardQueries;
  @Autowired PaymentApprovals approvals;
  @Autowired PaymentTransactions transactions;
  @MockitoSpyBean MockCardIssuer issuer;
  MockMvc mvc;

  @BeforeEach
  void setup(@Autowired WebApplicationContext context) {
    jdbc.update(
        "insert into merchant(id,name,status) values (?,'shop','ACTIVE') on conflict do nothing",
        MERCHANT);
    mvc = MockMvcBuilders.webAppContextSetup(context).build();
  }

  ResultActions create(String key, String amount) throws Exception {
    return mvc.perform(
        post(PATH)
            .header("Authorization", AUTH)
            .header("Idempotency-Key", key)
            .contentType("application/json")
            .content("{\"currency\":\"KRW\",\"amount\":" + amount + "}"));
  }

  String register(String key, String amount) throws Exception {
    return create(key, amount)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("READY"))
        .andReturn()
        .getResponse()
        .getHeader("Location");
  }

  ResultActions approve(String path, String key, String token) throws Exception {
    return mvc.perform(
        post(path + "/approvals")
            .header("Authorization", AUTH)
            .header("Idempotency-Key", key)
            .contentType("application/json")
            .content("{\"paymentToken\":\"" + token + "\"}"));
  }

  ResultActions read(String path) throws Exception {
    return mvc.perform(get(path).header("Authorization", AUTH));
  }

  static String key() {
    return UUID.randomUUID().toString();
  }

  static UUID id(String path) {
    return UUID.fromString(path.substring(PATH.length() + 1));
  }

  void mode(Mode mode) {
    var configured = new MockCardIssuer(cardCommands, cardQueries, mode);
    doAnswer(invocation -> configured.submit(invocation.getArgument(0), invocation.getArgument(1)))
        .when(issuer)
        .submit(any(), anyLong());
  }

  void reconcile(String path) {
    jdbc.update("update payment set updated_at=now()-interval '1 minute' where id=?", id(path));
    approvals.reconcile();
  }

  @Test
  void replayAndLookupHaveDifferentContracts() throws Exception {
    String createKey = key(), approvalKey = key();
    String path = register(createKey, "100000000");
    approve(path, approvalKey, "mock-card").andExpect(status().isOk());
    approve(path, approvalKey, "mock-card")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("APPROVED"));
    approve(path, approvalKey, "mock-different").andExpect(status().isConflict());
    approve(path, key(), "mock-card").andExpect(status().isConflict());
    assertThat(register(createKey, "100000000")).isEqualTo(path);
    create(createKey, "1").andExpect(status().isConflict());
    read(path)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.cancelableAmount").value(100000000))
        .andExpect(jsonPath("$.status").value("APPROVED"));
    assertThat(
            jdbc.queryForList(
                "select status from payment_event where payment_id=? order by sequence",
                String.class,
                id(path)))
        .containsExactly("READY", "APPROVING", "APPROVED");
    String other = register(key(), "1");
    approve(other, approvalKey, "mock-card").andExpect(status().isConflict());
    read(other).andExpect(jsonPath("$.status").value("READY"));
  }

  @Test
  void repeatDuringIssuerCallReturnsPendingWithoutHoldingPaymentLock() throws Exception {
    String path = register(key(), "42"), approvalKey = key();
    var enteredIssuer = new CountDownLatch(1);
    var releaseIssuer = new CountDownLatch(1);
    doAnswer(
            invocation -> {
              enteredIssuer.countDown();
              if (!releaseIssuer.await(10, TimeUnit.SECONDS))
                throw new AssertionError("Mock issuer was not released");
              return invocation.callRealMethod();
            })
        .when(issuer)
        .submit(id(path), 42);
    try (var pool = Executors.newSingleThreadExecutor()) {
      var first =
          pool.submit(
              () -> approve(path, approvalKey, "mock-card").andReturn().getResponse().getStatus());
      try {
        assertThat(enteredIssuer.await(5, TimeUnit.SECONDS)).isTrue();
        approve(path, approvalKey, "mock-card")
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.status").value("APPROVING"));
        read(path).andExpect(jsonPath("$.status").value("APPROVING"));
      } finally {
        releaseIssuer.countDown();
      }
      assertThat(first.get(5, TimeUnit.SECONDS)).isEqualTo(200);
      verify(issuer, times(1)).submit(id(path), 42);
    }
  }

  @Test
  void declineIsFinalAndReplayable() throws Exception {
    mode(Mode.DECLINE);
    String path = register(key(), "1"), k = key();
    approve(path, k, "mock-card")
        .andExpect(status().is(422))
        .andExpect(jsonPath("$.code").value("CARD_DECLINED"));
    approve(path, k, "mock-card").andExpect(status().is(422));
    read(path)
        .andExpect(jsonPath("$.status").value("DECLINED"))
        .andExpect(jsonPath("$.cancelableAmount").value(0));
  }

  @ParameterizedTest
  @ValueSource(strings = {"DELAY", "TIMEOUT_AFTER_COMMIT", "TIMEOUT_BEFORE_COMMIT"})
  void uncertainApprovalConvergesAfterIssuerRecovery(String configuredMode) throws Exception {
    mode(Mode.valueOf(configuredMode));
    String path = register(key(), "10000"), k = key();
    approve(path, k, "mock-card")
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.status").value("UNKNOWN"));
    approve(path, k, "mock-card").andExpect(status().isAccepted());
    if (configuredMode.equals("DELAY")) {
      reconcile(path);
      read(path).andExpect(jsonPath("$.status").value("UNKNOWN"));
      jdbc.update("update mock_card_approval set visible_at=now() where reference=?", id(path));
    }
    mode(Mode.APPROVE);
    reconcile(path);
    read(path).andExpect(jsonPath("$.status").value("APPROVED"));
    assertThat(
            jdbc.queryForObject(
                "select count(*) from mock_card_approval where reference=?",
                Integer.class,
                id(path)))
        .isEqualTo(1);
  }

  @Test
  void recoversClaimCommittedBeforeProcessStopped() throws Exception {
    String path = register(key(), "10");
    transactions.begin(MERCHANT, id(path), key(), "a".repeat(64));
    reconcile(path);
    read(path).andExpect(jsonPath("$.status").value("APPROVED"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"0", "100000001", "1.5", "\"1\"", "null"})
  void rejectsInvalidAmounts(String amount) throws Exception {
    create(key(), amount).andExpect(status().isBadRequest());
  }

  @Test
  void enforcesOwnershipAndCredentials() throws Exception {
    mvc.perform(get(PATH + "/" + key())).andExpect(status().isUnauthorized());
    mvc.perform(post(PATH).header("Authorization", "Bearer wrong"))
        .andExpect(status().isUnauthorized());
    UUID other = UUID.randomUUID();
    jdbc.update("insert into merchant(id,name,status) values (?,'another','ACTIVE')", other);
    String path = PATH + "/" + transactions.create(other, key(), 20).getId();
    read(path).andExpect(status().isNotFound());
    approve(path, key(), "mock-card").andExpect(status().isNotFound());
  }

  private <T> List<T> race(Callable<T> a, Callable<T> b) throws Exception {
    var start = new CyclicBarrier(2);
    try (var pool = Executors.newFixedThreadPool(2)) {
      var first =
          pool.submit(
              () -> {
                start.await(5, TimeUnit.SECONDS);
                return a.call();
              });
      var second =
          pool.submit(
              () -> {
                start.await(5, TimeUnit.SECONDS);
                return b.call();
              });
      return List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
    }
  }

  @Test
  void concurrentCreationAndApprovalHaveOneEffect() throws Exception {
    String k = key();
    var locations = race(() -> register(k, "42"), () -> register(k, "42"));
    String path = locations.getFirst();
    assertThat(locations).containsOnly(path);
    var codes =
        race(
            () -> approve(path, key(), "mock-card").andReturn().getResponse().getStatus(),
            () -> approve(path, key(), "mock-card").andReturn().getResponse().getStatus());
    assertThat(codes).containsExactlyInAnyOrder(200, 409);
    verify(issuer, times(1)).submit(id(path), 42);
  }
}
