package com.checkout.payment.gateway.model;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.util.List;

/** Body returned when the gateway rejects a request without calling the bank. */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record RejectedPaymentResponse(PaymentStatus status, List<String> errorCodes) {

  public static RejectedPaymentResponse of(List<String> errorCodes) {
    return new RejectedPaymentResponse(PaymentStatus.REJECTED, errorCodes);
  }
}
