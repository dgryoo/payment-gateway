package com.ryoo.payment_gateway.merchant.web;

import com.ryoo.payment_gateway.auth.AdminEndpoint;
import com.ryoo.payment_gateway.merchant.domain.Merchant;
import com.ryoo.payment_gateway.merchant.service.MerchantService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@AdminEndpoint
@RestController
@RequestMapping("/v1/admin/merchants")
public class MerchantAdminController {
  record Registration(@NotBlank @Size(max = 255) String name) {}

  record Details(UUID merchantId, String name, Merchant.Status status) {
    static Details from(Merchant merchant) {
      return new Details(merchant.getId(), merchant.getName(), merchant.getStatus());
    }
  }

  private final MerchantService service;

  public MerchantAdminController(MerchantService service) {
    this.service = service;
  }

  @PostMapping
  ResponseEntity<Details> register(@Valid @RequestBody Registration request) {
    var result = Details.from(service.register(request.name()));
    return ResponseEntity.created(URI.create("/v1/admin/merchants/" + result.merchantId()))
        .body(result);
  }

  record Changes(@Size(max = 255) String name, Merchant.Status status) {}

  @PatchMapping("/{id}")
  ResponseEntity<Details> update(@PathVariable UUID id, @Valid @RequestBody Changes body) {
    if ((body.name() == null && body.status() == null)
        || (body.name() != null && body.name().isBlank()))
      return ResponseEntity.badRequest().build();
    return ResponseEntity.of(service.update(id, body.name(), body.status()).map(Details::from));
  }

  @GetMapping("/{id}")
  ResponseEntity<Details> find(@PathVariable UUID id) {
    return ResponseEntity.of(service.find(id).map(Details::from));
  }
}
