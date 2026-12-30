package com.checkout.payment.gateway.exception;

/** The acquiring bank could not process the request (error status, timeout, bad response). */
public class BankUnavailableException extends RuntimeException {

  public BankUnavailableException(String message, Throwable cause) {
    super(message, cause);
  }
}
