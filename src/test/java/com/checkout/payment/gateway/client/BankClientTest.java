package com.checkout.payment.gateway.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServiceUnavailable;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.checkout.payment.gateway.exception.BankUnavailableException;
import com.checkout.payment.gateway.model.PostPaymentRequest;
import java.net.SocketTimeoutException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

class BankClientTest {

  private static final String BASE_URL = "http://bank.test";

  private MockRestServiceServer server;
  private BankClient client;

  @BeforeEach
  void setUp() {
    // Plain RestTemplate: the client must not rely on the app's global Jackson settings.
    RestTemplate restTemplate = new RestTemplate();
    server = MockRestServiceServer.bindTo(restTemplate).build();
    client = new BankClient(restTemplate, BASE_URL);
  }

  private static PostPaymentRequest request() {
    return new PostPaymentRequest("2222405343248877", 4, 2027, "GBP", 100L, "012");
  }

  @Test
  void sendsBankRequestInSimulatorFormat() {
    server.expect(requestTo(BASE_URL + "/payments"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
        .andExpect(content().json("""
            {"card_number":"2222405343248877","expiry_date":"04/2027",
             "currency":"GBP","amount":100,"cvv":"012"}
            """, true))
        .andRespond(withSuccess("{\"authorized\":true,\"authorization_code\":\"abc\"}",
            MediaType.APPLICATION_JSON));

    client.authorize(request());

    server.verify();
  }

  @Test
  void mapsAuthorizedResponse() {
    server.expect(requestTo(BASE_URL + "/payments"))
        .andRespond(withSuccess("{\"authorized\":true,\"authorization_code\":\"abc\"}",
            MediaType.APPLICATION_JSON));

    BankResponse response = client.authorize(request());

    assertThat(response.authorized()).isTrue();
    assertThat(response.authorizationCode()).isEqualTo("abc");
  }

  @Test
  void mapsDeclinedResponse() {
    server.expect(requestTo(BASE_URL + "/payments"))
        .andRespond(withSuccess("{\"authorized\":false,\"authorization_code\":\"\"}",
            MediaType.APPLICATION_JSON));

    assertThat(client.authorize(request()).authorized()).isFalse();
  }

  @Test
  void serviceUnavailableThrowsBankUnavailable() {
    server.expect(requestTo(BASE_URL + "/payments")).andRespond(withServiceUnavailable());

    assertThatThrownBy(() -> client.authorize(request()))
        .isInstanceOf(BankUnavailableException.class);
  }

  @Test
  void badRequestFromBankThrowsBankUnavailable() {
    server.expect(requestTo(BASE_URL + "/payments"))
        .andRespond(withStatus(HttpStatus.BAD_REQUEST)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"error_message\":\"Not all required properties were sent\"}"));

    assertThatThrownBy(() -> client.authorize(request()))
        .isInstanceOf(BankUnavailableException.class);
  }

  @Test
  void timeoutThrowsBankUnavailable() {
    server.expect(requestTo(BASE_URL + "/payments"))
        .andRespond(req -> {
          throw new SocketTimeoutException("Read timed out");
        });

    assertThatThrownBy(() -> client.authorize(request()))
        .isInstanceOf(BankUnavailableException.class);
  }

  @Test
  void emptyBodyFromBankThrowsBankUnavailable() {
    server.expect(requestTo(BASE_URL + "/payments"))
        .andRespond(withSuccess());

    assertThatThrownBy(() -> client.authorize(request()))
        .isInstanceOf(BankUnavailableException.class);
  }
}
