package com.ryoo.payment_gateway.payment.service;

public class PaymentConflict extends RuntimeException {
  public PaymentConflict(String code) {
    super(code);
  }
}
