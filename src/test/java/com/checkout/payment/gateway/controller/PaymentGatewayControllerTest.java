package com.checkout.payment.gateway.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.checkout.payment.gateway.client.BankClient;
import com.checkout.payment.gateway.client.BankResponse;
import com.checkout.payment.gateway.exception.BankUnavailableException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
class PaymentGatewayControllerTest {

  private static final String CARD = "2222405343248877";

  @TestConfiguration
  static class FixedClockConfig {
    @Bean
    @Primary
    Clock fixedClock() {
      return Clock.fixed(Instant.parse("2026-12-15T10:00:00Z"), ZoneOffset.UTC);
    }
  }

  @Autowired
  private MockMvc mvc;

  @MockBean
  private BankClient bankClient;

  // Plain mapper used only to build request bodies in tests.
  private final ObjectMapper mapper = new ObjectMapper();

  private static Map<String, Object> validBody() {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("card_number", CARD);
    body.put("expiry_month", 4);
    body.put("expiry_year", 2027);
    body.put("currency", "GBP");
    body.put("amount", 100);
    body.put("cvv", "123");
    return body;
  }

  private ResultActions postPayment(Object body) throws Exception {
    String json = body instanceof String s ? s : mapper.writeValueAsString(body);
    return mvc.perform(post("/payments").contentType(MediaType.APPLICATION_JSON).content(json));
  }

  private void bankReturns(boolean authorized) {
    when(bankClient.authorize(any())).thenReturn(new BankResponse(authorized, "code"));
  }

  // --- POST: processed by the bank ---

  @Test
  void authorizedPaymentReturns201WithPaymentDetails() throws Exception {
    bankReturns(true);

    postPayment(validBody())
        .andExpect(status().isCreated())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
        .andExpect(jsonPath("$.id").isNotEmpty())
        .andExpect(jsonPath("$.status").value("Authorized"))
        .andExpect(jsonPath("$.card_number_last_four").value("8877"))
        .andExpect(jsonPath("$.expiry_month").value(4))
        .andExpect(jsonPath("$.expiry_year").value(2027))
        .andExpect(jsonPath("$.currency").value("GBP"))
        .andExpect(jsonPath("$.amount").value(100));
  }

  @Test
  void declinedPaymentReturns201WithDeclinedStatus() throws Exception {
    bankReturns(false);

    postPayment(validBody())
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("Declined"));
  }

  @Test
  void responseNeverContainsFullCardNumberOrCvv() throws Exception {
    bankReturns(true);

    postPayment(validBody())
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.card_number").doesNotExist())
        .andExpect(jsonPath("$.cvv").doesNotExist())
        .andExpect(content().string(not(containsString(CARD))));
  }

  @Test
  void lastFourKeepsLeadingZero() throws Exception {
    bankReturns(true);
    Map<String, Object> body = validBody();
    body.put("card_number", "4111111111110123");

    postPayment(body).andExpect(jsonPath("$.card_number_last_four").value("0123"));
  }

  @Test
  void expiryInCurrentMonthIsAccepted() throws Exception {
    bankReturns(true);
    Map<String, Object> body = validBody();
    body.put("expiry_month", 12);
    body.put("expiry_year", 2026);

    postPayment(body).andExpect(status().isCreated());
  }

  @Test
  void bankUnavailableReturns502() throws Exception {
    when(bankClient.authorize(any())).thenThrow(new BankUnavailableException("down", null));

    postPayment(validBody())
        .andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.message").isNotEmpty())
        .andExpect(jsonPath("$.id").doesNotExist());
  }

  // --- POST: rejected by the gateway (422) ---

  static Stream<Arguments> invalidFields() {
    return Stream.of(
        Arguments.of("card_number", null, "card_number_required"),
        Arguments.of("card_number", "2222405343248", "card_number_invalid"),
        Arguments.of("card_number", "22224053432488771234", "card_number_invalid"),
        Arguments.of("card_number", "2222abcd43248877", "card_number_invalid"),
        Arguments.of("expiry_month", null, "expiry_month_required"),
        Arguments.of("expiry_month", 0, "expiry_month_invalid"),
        Arguments.of("expiry_month", 13, "expiry_month_invalid"),
        Arguments.of("expiry_year", null, "expiry_year_required"),
        Arguments.of("expiry_year", 2025, "card_expired"),
        Arguments.of("currency", null, "currency_required"),
        Arguments.of("currency", "JPY", "currency_not_supported"),
        Arguments.of("currency", "gbp", "currency_not_supported"),
        Arguments.of("amount", null, "amount_required"),
        Arguments.of("amount", 0, "amount_invalid"),
        Arguments.of("amount", -100, "amount_invalid"),
        Arguments.of("cvv", null, "cvv_required"),
        Arguments.of("cvv", "12", "cvv_invalid"),
        Arguments.of("cvv", "12345", "cvv_invalid"),
        Arguments.of("cvv", "12a", "cvv_invalid"));
  }

  @ParameterizedTest(name = "{0}={1} -> {2}")
  @MethodSource("invalidFields")
  void invalidFieldIsRejectedWith422AndBankIsNotCalled(String field, Object value,
      String errorCode) throws Exception {
    Map<String, Object> body = validBody();
    if (value == null) {
      body.remove(field);
    } else {
      body.put(field, value);
    }

    postPayment(body)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.status").value("Rejected"))
        .andExpect(jsonPath("$.error_codes.length()").value(1))
        .andExpect(jsonPath("$.error_codes[0]").value(errorCode))
        .andExpect(jsonPath("$.id").doesNotExist());

    verifyNoInteractions(bankClient);
  }

  @Test
  void expiredMonthInCurrentYearIsRejected() throws Exception {
    Map<String, Object> body = validBody();
    body.put("expiry_month", 11);
    body.put("expiry_year", 2026);

    postPayment(body)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.error_codes[0]").value("card_expired"));
    verifyNoInteractions(bankClient);
  }

  @Test
  void explicitNullFieldIsTreatedAsMissing() throws Exception {
    Map<String, Object> body = validBody();
    body.put("cvv", null);

    postPayment(body)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.error_codes[0]").value("cvv_required"));
  }

  @Test
  void emptyJsonObjectReportsAllRequiredFields() throws Exception {
    postPayment("{}")
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.status").value("Rejected"))
        .andExpect(jsonPath("$.error_codes.length()").value(6));
    verifyNoInteractions(bankClient);
  }

  // --- POST: wrong JSON type for a field (422, field-specific code) ---

  private static String validJsonWith(String original, String replacement) {
    String json = "{\"card_number\":\"" + CARD + "\",\"expiry_month\":4,\"expiry_year\":2027,"
        + "\"currency\":\"GBP\",\"amount\":100,\"cvv\":\"123\"}";
    return json.replace(original, replacement);
  }

  static Stream<Arguments> wrongTypeBodies() {
    return Stream.of(
        Arguments.of("decimal amount",
            validJsonWith("\"amount\":100", "\"amount\":10.5"), "amount_invalid"),
        Arguments.of("amount as string",
            validJsonWith("\"amount\":100", "\"amount\":\"100\""), "amount_invalid"),
        Arguments.of("month as string",
            validJsonWith("\"expiry_month\":4", "\"expiry_month\":\"4\""),
            "expiry_month_invalid"),
        Arguments.of("year as decimal",
            validJsonWith("\"expiry_year\":2027", "\"expiry_year\":2027.5"),
            "expiry_year_invalid"),
        Arguments.of("card number as number",
            validJsonWith("\"card_number\":\"" + CARD + "\"", "\"card_number\":" + CARD),
            "card_number_invalid"),
        Arguments.of("cvv as number",
            validJsonWith("\"cvv\":\"123\"", "\"cvv\":123"), "cvv_invalid"),
        Arguments.of("currency as object",
            validJsonWith("\"currency\":\"GBP\"", "\"currency\":{}"), "currency_not_supported"));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("wrongTypeBodies")
  void wrongFieldTypeIsRejectedWith422AndBankIsNotCalled(String description, String json,
      String errorCode) throws Exception {
    postPayment(json)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.status").value("Rejected"))
        .andExpect(jsonPath("$.error_codes.length()").value(1))
        .andExpect(jsonPath("$.error_codes[0]").value(errorCode));

    verifyNoInteractions(bankClient);
  }

  @Test
  void wrongTypeResponseDoesNotEchoCardNumber() throws Exception {
    postPayment(validJsonWith("\"amount\":100", "\"amount\":10.5"))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(content().string(not(containsString(CARD))));
  }

  // --- POST: unparseable body (400) ---

  static Stream<Arguments> unparseableBodies() {
    return Stream.of(
        Arguments.of("broken json", "{\"card_number\": "),
        Arguments.of("json array", "[]"),
        Arguments.of("plain text", "hello"),
        Arguments.of("empty body", ""));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("unparseableBodies")
  void unparseableBodyIsRejectedWith400AndBankIsNotCalled(String description, String json)
      throws Exception {
    postPayment(json)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value("Rejected"))
        .andExpect(jsonPath("$.error_codes[0]").value("request_body_invalid"));

    verifyNoInteractions(bankClient);
  }

  // --- GET ---

  @Test
  void createdPaymentCanBeRetrieved() throws Exception {
    bankReturns(true);
    String created = postPayment(validBody())
        .andExpect(status().isCreated())
        .andReturn().getResponse().getContentAsString();
    JsonNode createdJson = mapper.readTree(created);
    String id = createdJson.get("id").asText();

    mvc.perform(get("/payments/" + id))
        .andExpect(status().isOk())
        .andExpect(content().json(created, true));
  }

  @Test
  void declinedPaymentCanBeRetrieved() throws Exception {
    bankReturns(false);
    String id = mapper.readTree(postPayment(validBody())
        .andReturn().getResponse().getContentAsString()).get("id").asText();

    mvc.perform(get("/payments/" + id))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("Declined"));
  }

  @Test
  void unknownPaymentIdReturns404() throws Exception {
    mvc.perform(get("/payments/" + UUID.randomUUID()))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("Payment not found"));
  }

  @Test
  void malformedPaymentIdReturns404() throws Exception {
    mvc.perform(get("/payments/not-a-uuid"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("Payment not found"));
  }

  // --- Observability ---

  @Test
  void everyResponseHasRequestIdHeader() throws Exception {
    mvc.perform(get("/payments/" + UUID.randomUUID()))
        .andExpect(header().exists("Request-Id"));
  }

  @Test
  void healthEndpointIsUp() throws Exception {
    mvc.perform(get("/actuator/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"));
  }
}
