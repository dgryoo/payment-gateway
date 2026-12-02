package com.ryoo.payment_gateway.payment.web;

import com.ryoo.payment_gateway.auth.MerchantEndpoint;
import com.ryoo.payment_gateway.merchant.service.MerchantService;
import jakarta.servlet.http.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.*;

@Configuration(proxyBeanMethods = false)
class PaymentAccess implements WebMvcConfigurer, HandlerInterceptor {
  private final UUID merchantId;
  private final byte[] credential;
  private final MerchantService merchants;

  PaymentAccess(
      @Value("${pg.merchant.id:}") String id,
      @Value("${pg.merchant.key:}") String key,
      MerchantService merchants) {
    merchantId = id.isBlank() ? null : UUID.fromString(id);
    credential = key.isBlank() ? null : ("Bearer " + key).getBytes(StandardCharsets.UTF_8);
    this.merchants = merchants;
  }

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(this);
  }

  @Override
  public boolean preHandle(
      HttpServletRequest request, HttpServletResponse response, Object handler) {
    if (!(handler instanceof HandlerMethod method)
        || !method.getBeanType().isAnnotationPresent(MerchantEndpoint.class)) return true;
    String header = request.getHeader(HttpHeaders.AUTHORIZATION);
    if (credential == null
        || merchantId == null
        || header == null
        || !MessageDigest.isEqual(credential, header.getBytes(StandardCharsets.UTF_8))
        || merchants.find(merchantId).isEmpty()) {
      response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
      response.setStatus(401);
      return false;
    }
    request.setAttribute("merchantId", merchantId);
    return true;
  }
}
