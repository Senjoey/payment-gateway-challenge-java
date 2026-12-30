package com.checkout.payment.gateway.client;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Request body expected by the acquiring bank simulator. */
record BankPaymentRequest(
    @JsonProperty("card_number") String cardNumber,
    @JsonProperty("expiry_date") String expiryDate,
    @JsonProperty("currency") String currency,
    @JsonProperty("amount") long amount,
    @JsonProperty("cvv") String cvv) {

  @Override
  public String toString() {
    return "BankPaymentRequest{cardNumber=****, expiryDate=" + expiryDate
        + ", currency=" + currency + ", amount=" + amount + ", cvv=***}";
  }
}
