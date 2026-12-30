package com.checkout.payment.gateway.model;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

/**
 * Merchant's payment request.
 *
 * <p>Fixes in the original template: it carried {@code card_number_last_four} instead of the full
 * card number (the bank could not be called), and used {@code int} for every field, which turned
 * missing values into 0 and dropped leading zeros (CVV "012" -> 12). Wrapper types keep missing
 * fields as {@code null}; card number and CVV are strings.
 */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record PostPaymentRequest(
    String cardNumber,
    Integer expiryMonth,
    Integer expiryYear,
    String currency,
    Long amount,
    String cvv) {

  /** Never print the card number or CVV (the original toString leaked the CVV into logs). */
  @Override
  public String toString() {
    return "PostPaymentRequest{cardNumber=****, expiryMonth=" + expiryMonth
        + ", expiryYear=" + expiryYear + ", currency=" + currency + ", amount=" + amount
        + ", cvv=***}";
  }
}
