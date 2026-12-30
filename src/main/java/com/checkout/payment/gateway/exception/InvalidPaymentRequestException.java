package com.checkout.payment.gateway.exception;

import java.util.List;

/** The gateway rejected the request without calling the bank. */
public class InvalidPaymentRequestException extends RuntimeException {

  private final List<String> errorCodes;

  public InvalidPaymentRequestException(List<String> errorCodes) {
    super("Invalid payment request: " + errorCodes);
    this.errorCodes = List.copyOf(errorCodes);
  }

  public List<String> getErrorCodes() {
    return errorCodes;
  }
}
