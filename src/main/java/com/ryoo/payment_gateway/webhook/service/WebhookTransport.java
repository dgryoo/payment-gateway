package com.ryoo.payment_gateway.webhook.service;

import com.ryoo.payment_gateway.api.ApiProblem;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.apache.hc.client5.http.SystemDefaultDnsResolver;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.config.*;
import org.apache.hc.client5.http.impl.classic.*;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class WebhookTransport {
  private final String allowedHost;
  private final String secret;
  private final CloseableHttpClient client;

  public WebhookTransport(
      @Value("${pg.webhook.host:}") String host, @Value("${pg.webhook.secret:}") String secret) {
    this.allowedHost = host;
    this.secret = secret;
    var manager =
        PoolingHttpClientConnectionManagerBuilder.create()
            .setDnsResolver(new PublicResolver())
            .setDefaultConnectionConfig(
                ConnectionConfig.custom()
                    .setConnectTimeout(Timeout.ofSeconds(3))
                    .setSocketTimeout(Timeout.ofSeconds(3))
                    .build())
            .build();
    client =
        HttpClients.custom()
            .setConnectionManager(manager)
            .disableRedirectHandling()
            .disableAutomaticRetries()
            .disableCookieManagement()
            .setDefaultRequestConfig(
                RequestConfig.custom().setResponseTimeout(Timeout.ofSeconds(3)).build())
            .build();
  }

  public URI target(String raw) {
    if (secret.isBlank() || allowedHost.isBlank())
      throw new ApiProblem(503, "WEBHOOK_NOT_CONFIGURED");
    try {
      URI uri = URI.create(raw);
      if ("https".equalsIgnoreCase(uri.getScheme())
          && allowedHost.equalsIgnoreCase(uri.getHost())
          && uri.getUserInfo() == null
          && uri.getFragment() == null
          && (uri.getPort() == -1 || uri.getPort() == 443)
          && uri.getHost().matches("[a-zA-Z][a-zA-Z0-9.-]*")) return uri;
    } catch (IllegalArgumentException ignored) {
    }
    throw new ApiProblem(400, "INVALID_WEBHOOK_URL");
  }

  static class PublicResolver extends SystemDefaultDnsResolver {
    @Override
    public InetAddress[] resolve(String host) throws UnknownHostException {
      var result = new ArrayList<InetAddress>();
      for (InetAddress address : super.resolve(host)) {
        byte[] bytes = address.getAddress();
        if (bytes.length != 4) continue;
        int a = Byte.toUnsignedInt(bytes[0]), b = Byte.toUnsignedInt(bytes[1]);
        if (address.isLoopbackAddress()
            || address.isSiteLocalAddress()
            || address.isLinkLocalAddress()
            || a == 0
            || a >= 224
            || (a == 100 && b >= 64 && b <= 127)
            || (a == 198 && (b == 18 || b == 19))
            || (a == 192 && b == 0))
          throw new UnknownHostException("Non-public webhook destination");
        result.add(address);
      }
      if (result.isEmpty()) throw new UnknownHostException("No public IPv4 address");
      return result.toArray(InetAddress[]::new);
    }
  }

  HttpPost signedRequest(String url, String payload, String timestamp) {
    var post = new HttpPost(target(url));
    post.setHeader("X-PG-Timestamp", timestamp);
    post.setHeader("X-PG-Signature", signature(secret, timestamp, payload));
    post.setEntity(new StringEntity(payload, ContentType.APPLICATION_JSON));
    return post;
  }

  public int send(String url, String payload) throws IOException {
    var post = signedRequest(url, payload, Long.toString(Instant.now().getEpochSecond()));
    // Only the status is needed. Close the stream without buffering an untrusted response body.
    try (var response = client.executeOpen(null, post, null)) {
      return response.getCode();
    }
  }

  public static String signature(String secret, String timestamp, String payload) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return HexFormat.of()
          .formatHex(mac.doFinal((timestamp + "." + payload).getBytes(StandardCharsets.UTF_8)));
    } catch (GeneralSecurityException ex) {
      throw new IllegalStateException(ex);
    }
  }

  @PreDestroy
  void close() throws IOException {
    client.close();
  }
}
