package com.ryoo.payment_gateway.webhook.service;

import static org.assertj.core.api.Assertions.*;

import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class WebhookTransportTests {
  @Test
  void signsExactRequestBytesAndTimestamp() throws Exception {
    var transport = new WebhookTransport("shop.example", "demo-test");
    try {
      var request =
          transport.signedRequest(
              "https://shop.example/results", "{\"eventId\":\"evt-1\"}", "1730000000");
      assertThat(request.getHeader("X-PG-Timestamp").getValue()).isEqualTo("1730000000");
      assertThat(request.getHeader("X-PG-Signature").getValue())
          .isEqualTo("59ad70bf0e4102a74465fdc002d569cd6481dd4b75fa3b74acf60d32f695cfee");
      assertThat(
              new String(request.getEntity().getContent().readAllBytes(), StandardCharsets.UTF_8))
          .isEqualTo("{\"eventId\":\"evt-1\"}");
    } finally {
      transport.close();
    }
  }

  @Test
  void rejectsNonPublicAddressesAtConnectionTime() {
    var resolver = new WebhookTransport.PublicResolver();
    for (String ip :
        new String[] {"127.0.0.1", "192.168.1.10", "169.254.169.254", "::1", "100.64.0.1"}) {
      assertThatThrownBy(() -> resolver.resolve(ip)).isInstanceOf(UnknownHostException.class);
    }
  }
}
