package com.ryoo.payment_gateway.api;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
class ProblemHandler {
  @ExceptionHandler(ApiProblem.class)
  ResponseEntity<Map<String, String>> handle(ApiProblem ex) {
    return ResponseEntity.status(ex.status()).body(Map.of("code", ex.getMessage()));
  }
}
