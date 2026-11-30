package com.ryoo.payment_gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest(properties = "pg.admin.token=merchant-test-only")
@Import(PaymentGatewayApplicationTests.Infrastructure.class)
@ActiveProfiles("test")
@Tag("integration")
class MerchantAdminApiTests {
  private static final String PATH = "/v1/admin/merchants";
  private static final String AUTH = "Bearer merchant-test-only";
  private MockMvc mvc;

  @BeforeEach
  void setUp(@Autowired WebApplicationContext context) {
    mvc = MockMvcBuilders.webAppContextSetup(context).build();
  }

  @Test
  void registrationReturnsRetrievableActiveMerchant() throws Exception {
    var response =
        mvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, AUTH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"테스트 가맹점\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.name").value("테스트 가맹점"))
            .andExpect(jsonPath("$.status").value("ACTIVE"))
            .andReturn()
            .getResponse();
    var location = response.getHeader(HttpHeaders.LOCATION);
    assertThat(location).startsWith(PATH + "/");
    mvc.perform(get(location).header(HttpHeaders.AUTHORIZATION, AUTH))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.merchantId").value(location.substring(PATH.length() + 1)))
        .andExpect(jsonPath("$.name").value("테스트 가맹점"))
        .andExpect(jsonPath("$.status").value("ACTIVE"));
  }

  @Test
  void requiresOperatorCredentialOnBothRoutes() throws Exception {
    mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"상점\"}"))
        .andExpect(status().isUnauthorized());
    mvc.perform(
            get(PATH + "/" + UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, "Bearer invalid"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void rejectsBlankNameAndReturnsNotFoundForUnknownId() throws Exception {
    mvc.perform(
            post(PATH)
                .header(HttpHeaders.AUTHORIZATION, AUTH)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"   \"}"))
        .andExpect(status().isBadRequest());
    mvc.perform(get(PATH + "/" + UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, AUTH))
        .andExpect(status().isNotFound());
  }
}
