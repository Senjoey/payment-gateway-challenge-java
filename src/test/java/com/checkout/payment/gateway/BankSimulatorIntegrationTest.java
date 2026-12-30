package com.checkout.payment.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * End-to-end tests against the real bank simulator. Requires {@code docker compose up -d}.
 * Run with {@code ./gradlew integrationTest}.
 */
@Tag("integration")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BankSimulatorIntegrationTest {

  @Autowired
  private TestRestTemplate rest;

  private final ObjectMapper mapper = new ObjectMapper();

  private ResponseEntity<String> postPayment(String cardNumber) {
    String body = """
        {"card_number":"%s","expiry_month":4,"expiry_year":2030,
         "currency":"GBP","amount":100,"cvv":"123"}
        """.formatted(cardNumber);
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);
    return rest.postForEntity("/payments", new HttpEntity<>(body, headers), String.class);
  }

  private JsonNode json(ResponseEntity<String> response) throws Exception {
    return mapper.readTree(response.getBody());
  }

  @Test
  void cardEndingInOddDigitIsAuthorized() throws Exception {
    ResponseEntity<String> response = postPayment("2222405343248877");

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(json(response).get("status").asText()).isEqualTo("Authorized");
  }

  @Test
  void cardEndingInEvenDigitIsDeclined() throws Exception {
    ResponseEntity<String> response = postPayment("2222405343248878");

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(json(response).get("status").asText()).isEqualTo("Declined");
  }

  @Test
  void cardEndingInZeroReturnsBadGateway() {
    ResponseEntity<String> response = postPayment("2222405343248870");

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
  }

  @Test
  void processedPaymentCanBeRetrieved() throws Exception {
    JsonNode created = json(postPayment("2222405343248877"));

    ResponseEntity<String> fetched =
        rest.getForEntity("/payments/" + created.get("id").asText(), String.class);

    assertThat(fetched.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(json(fetched)).isEqualTo(created);
  }

  @Test
  void invalidRequestIsRejectedWithoutReachingBank() throws Exception {
    ResponseEntity<String> response = postPayment("123");

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    assertThat(json(response).get("status").asText()).isEqualTo("Rejected");
  }
}
