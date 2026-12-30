package com.checkout.payment.gateway.validation;

import static org.assertj.core.api.Assertions.assertThat;

import com.checkout.payment.gateway.model.PostPaymentRequest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PaymentRequestValidatorTest {

  // "Now" is fixed to December 2026 so expiry tests are deterministic.
  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-12-15T10:00:00Z"), ZoneOffset.UTC);

  private final PaymentRequestValidator validator = new PaymentRequestValidator(CLOCK);

  private static PostPaymentRequest request(String cardNumber, Integer month, Integer year,
      String currency, Long amount, String cvv) {
    return new PostPaymentRequest(cardNumber, month, year, currency, amount, cvv);
  }

  private static PostPaymentRequest valid() {
    return request("2222405343248877", 4, 2027, "GBP", 100L, "123");
  }

  @Test
  void validRequestHasNoErrors() {
    assertThat(validator.validate(valid())).isEmpty();
  }

  @Test
  void allFieldsMissingReturnsEveryRequiredErrorInFieldOrder() {
    assertThat(validator.validate(request(null, null, null, null, null, null)))
        .containsExactly(
            "card_number_required",
            "expiry_month_required",
            "expiry_year_required",
            "currency_required",
            "amount_required",
            "cvv_required");
  }

  @Test
  void multipleInvalidFieldsAreAllReported() {
    assertThat(validator.validate(request("123", 4, 2027, "JPY", 100L, "12")))
        .containsExactly("card_number_invalid", "currency_not_supported", "cvv_invalid");
  }

  // --- card number ---

  @ParameterizedTest
  @ValueSource(strings = {"22224053432488", "2222405343248877123"})
  void cardNumberWith14Or19DigitsIsValid(String cardNumber) {
    assertThat(validator.validate(request(cardNumber, 4, 2027, "GBP", 100L, "123"))).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"2222405343248", "22224053432488771234", "2222405343248abc",
      "2222 4053 4324 8877", "-222405343248877", ""})
  void cardNumberWithWrongLengthOrNonDigitsIsInvalid(String cardNumber) {
    assertThat(validator.validate(request(cardNumber, 4, 2027, "GBP", 100L, "123")))
        .containsExactly("card_number_invalid");
  }

  // --- expiry month ---

  @ParameterizedTest
  @ValueSource(ints = {1, 12})
  void expiryMonthBoundariesAreValid(int month) {
    assertThat(validator.validate(request("2222405343248877", month, 2027, "GBP", 100L, "123")))
        .isEmpty();
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 13, -1})
  void expiryMonthOutOfRangeIsInvalid(int month) {
    assertThat(validator.validate(request("2222405343248877", month, 2027, "GBP", 100L, "123")))
        .containsExactly("expiry_month_invalid");
  }

  @Test
  void invalidMonthDoesNotAlsoReportCardExpired() {
    assertThat(validator.validate(request("2222405343248877", 13, 2020, "GBP", 100L, "123")))
        .containsExactly("expiry_month_invalid");
  }

  // --- expiry date in the future ---

  @Test
  void expiryInCurrentMonthIsValid() {
    assertThat(validator.validate(request("2222405343248877", 12, 2026, "GBP", 100L, "123")))
        .isEmpty();
  }

  @Test
  void expiryNextMonthIsValid() {
    assertThat(validator.validate(request("2222405343248877", 1, 2027, "GBP", 100L, "123")))
        .isEmpty();
  }

  @Test
  void expiryLastMonthIsExpired() {
    assertThat(validator.validate(request("2222405343248877", 11, 2026, "GBP", 100L, "123")))
        .containsExactly("card_expired");
  }

  @Test
  void expiryInPastYearIsExpired() {
    assertThat(validator.validate(request("2222405343248877", 12, 2025, "GBP", 100L, "123")))
        .containsExactly("card_expired");
  }

  @Test
  void twoDigitYearIsTreatedAsPastAndExpired() {
    assertThat(validator.validate(request("2222405343248877", 4, 27, "GBP", 100L, "123")))
        .containsExactly("card_expired");
  }

  @Test
  void missingYearReportsOnlyYearRequired() {
    assertThat(validator.validate(request("2222405343248877", 4, null, "GBP", 100L, "123")))
        .containsExactly("expiry_year_required");
  }

  // --- currency ---

  @ParameterizedTest
  @ValueSource(strings = {"USD", "GBP", "EUR"})
  void supportedCurrenciesAreValid(String currency) {
    assertThat(validator.validate(request("2222405343248877", 4, 2027, currency, 100L, "123")))
        .isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"JPY", "usd", "US", "USDD", ""})
  void unsupportedOrMalformedCurrencyIsRejected(String currency) {
    assertThat(validator.validate(request("2222405343248877", 4, 2027, currency, 100L, "123")))
        .containsExactly("currency_not_supported");
  }

  // --- amount ---

  @Test
  void amountOfOneMinorUnitIsValid() {
    assertThat(validator.validate(request("2222405343248877", 4, 2027, "GBP", 1L, "123")))
        .isEmpty();
  }

  @ParameterizedTest
  @ValueSource(longs = {0, -1})
  void zeroOrNegativeAmountIsInvalid(long amount) {
    assertThat(validator.validate(request("2222405343248877", 4, 2027, "GBP", amount, "123")))
        .containsExactly("amount_invalid");
  }

  // --- cvv ---

  @ParameterizedTest
  @ValueSource(strings = {"123", "1234", "012"})
  void cvvWith3Or4DigitsIsValid(String cvv) {
    assertThat(validator.validate(request("2222405343248877", 4, 2027, "GBP", 100L, cvv)))
        .isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"12", "12345", "12a", " 123", ""})
  void cvvWithWrongLengthOrNonDigitsIsInvalid(String cvv) {
    assertThat(validator.validate(request("2222405343248877", 4, 2027, "GBP", 100L, cvv)))
        .containsExactly("cvv_invalid");
  }
}
