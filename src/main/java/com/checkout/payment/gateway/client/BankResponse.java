package com.checkout.payment.gateway.client;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Response from the acquiring bank. {@code authorized} is null if the bank omitted it. */
public record BankResponse(
    @JsonProperty("authorized") Boolean authorized,
    @JsonProperty("authorization_code") String authorizationCode) {
}
