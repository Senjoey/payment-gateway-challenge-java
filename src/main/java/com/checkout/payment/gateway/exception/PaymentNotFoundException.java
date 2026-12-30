package com.checkout.payment.gateway.exception;

/**
 * No payment with the requested id. Replaces the template's {@code EventProcessingException},
 * whose name did not describe the "not found" case it was used for.
 */
public class PaymentNotFoundException extends RuntimeException {

  public PaymentNotFoundException(String id) {
    super("Payment not found: " + id);
  }
}
