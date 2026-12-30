package com.checkout.payment.gateway.client;

import com.checkout.payment.gateway.exception.BankUnavailableException;
import com.checkout.payment.gateway.model.PostPaymentRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

/**
 * HTTP client for the acquiring bank. Any failure (error status, timeout, unreadable or empty
 * body) becomes a {@link BankUnavailableException}, so callers handle a single error type.
 */
@Component
public class BankClient {

  private final RestTemplate restTemplate;
  private final String paymentsUrl;

  public BankClient(RestTemplate restTemplate, @Value("${bank.base-url}") String baseUrl) {
    this.restTemplate = restTemplate;
    this.paymentsUrl = baseUrl + "/payments";
  }

  public BankResponse authorize(PostPaymentRequest request) {
    BankPaymentRequest body = new BankPaymentRequest(
        request.cardNumber(),
        // Zero-padded MM/YYYY; the template formatted "4/2025" instead of "04/2025".
        String.format("%02d/%d", request.expiryMonth(), request.expiryYear()),
        request.currency(),
        request.amount(),
        request.cvv());

    BankResponse response;
    try {
      response = restTemplate.postForObject(paymentsUrl, body, BankResponse.class);
    } catch (RestClientException e) {
      // e.getMessage() may include the response body, never the request, so it is safe to keep.
      throw new BankUnavailableException("Bank call failed: " + e.getMessage(), e);
    }
    if (response == null || response.authorized() == null) {
      throw new BankUnavailableException("Bank returned an empty or incomplete response", null);
    }
    return response;
  }
}
