package com.checkout.payment.gateway.exception;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.model.ErrorResponse;
import com.checkout.payment.gateway.model.RejectedPaymentResponse;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps exceptions to HTTP responses. Never logs request bodies (they contain card data). */
@RestControllerAdvice
public class CommonExceptionHandler {

  private static final Logger LOG = LoggerFactory.getLogger(CommonExceptionHandler.class);

  // Error code for a field whose JSON type is wrong (e.g. "amount": 10.5, "cvv": 123).
  private static final Map<String, String> TYPE_ERROR_CODES = Map.of(
      "card_number", "card_number_invalid",
      "expiry_month", "expiry_month_invalid",
      "expiry_year", "expiry_year_invalid",
      "currency", "currency_not_supported",
      "amount", "amount_invalid",
      "cvv", "cvv_invalid");

  private final MeterRegistry meterRegistry;

  public CommonExceptionHandler(MeterRegistry meterRegistry) {
    this.meterRegistry = meterRegistry;
  }

  @ExceptionHandler(InvalidPaymentRequestException.class)
  public ResponseEntity<RejectedPaymentResponse> handleInvalidRequest(
      InvalidPaymentRequestException ex) {
    return ResponseEntity.unprocessableEntity()
        .body(RejectedPaymentResponse.of(ex.getErrorCodes()));
  }

  /**
   * Body could not be read. A wrong type on a known field is still "invalid data" (422, as
   * Checkout.com); anything unparseable is a 400. The exception message is not logged because
   * Jackson includes the offending value, which may be a card number.
   */
  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<RejectedPaymentResponse> handleUnreadableBody(
      HttpMessageNotReadableException ex) {
    meterRegistry.counter("payments", "status", PaymentStatus.REJECTED.getName()).increment();

    if (ex.getCause() instanceof MismatchedInputException mismatch
        && !mismatch.getPath().isEmpty()) {
      String field = mismatch.getPath().get(0).getFieldName();
      String code = TYPE_ERROR_CODES.get(field);
      if (code != null) {
        LOG.info("Payment rejected: wrong JSON type for field {}", field);
        return ResponseEntity.unprocessableEntity().body(RejectedPaymentResponse.of(List.of(code)));
      }
    }
    LOG.info("Payment rejected: request body is not a valid JSON object");
    return ResponseEntity.badRequest()
        .body(RejectedPaymentResponse.of(List.of("request_body_invalid")));
  }

  /** Logged at INFO: a 404 is a normal client outcome (the template logged it as ERROR). */
  @ExceptionHandler(PaymentNotFoundException.class)
  public ResponseEntity<ErrorResponse> handleNotFound(PaymentNotFoundException ex) {
    LOG.info(ex.getMessage());
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(new ErrorResponse("Payment not found"));
  }

  @ExceptionHandler(BankUnavailableException.class)
  public ResponseEntity<ErrorResponse> handleBankUnavailable(BankUnavailableException ex) {
    LOG.error("Acquiring bank unavailable", ex);
    return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
        .body(new ErrorResponse("Acquiring bank unavailable, please retry later"));
  }
}
