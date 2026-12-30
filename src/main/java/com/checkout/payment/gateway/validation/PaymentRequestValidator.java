package com.checkout.payment.gateway.validation;

import com.checkout.payment.gateway.model.PostPaymentRequest;
import java.time.Clock;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Business validation of a payment request. Returns error codes in field order; empty = valid.
 * Plain class with an injected {@link Clock} so expiry checks are deterministic in tests.
 */
@Component
public class PaymentRequestValidator {

  // The spec asks to validate against no more than 3 ISO currency codes.
  static final Set<String> SUPPORTED_CURRENCIES = Set.of("USD", "GBP", "EUR");

  private static final Pattern CARD_NUMBER = Pattern.compile("\\d{14,19}");
  private static final Pattern CVV = Pattern.compile("\\d{3,4}");

  private final Clock clock;

  public PaymentRequestValidator(Clock clock) {
    this.clock = clock;
  }

  public List<String> validate(PostPaymentRequest request) {
    List<String> errors = new ArrayList<>();

    if (request.cardNumber() == null) {
      errors.add("card_number_required");
    } else if (!CARD_NUMBER.matcher(request.cardNumber()).matches()) {
      errors.add("card_number_invalid");
    }

    Integer month = request.expiryMonth();
    Integer year = request.expiryYear();
    boolean monthValid = false;
    if (month == null) {
      errors.add("expiry_month_required");
    } else if (month < 1 || month > 12) {
      errors.add("expiry_month_invalid");
    } else {
      monthValid = true;
    }
    if (year == null) {
      errors.add("expiry_year_required");
    } else if (monthValid && isExpired(month, year)) {
      errors.add("card_expired");
    }

    if (request.currency() == null) {
      errors.add("currency_required");
    } else if (!SUPPORTED_CURRENCIES.contains(request.currency())) {
      errors.add("currency_not_supported");
    }

    if (request.amount() == null) {
      errors.add("amount_required");
    } else if (request.amount() <= 0) {
      errors.add("amount_invalid");
    }

    if (request.cvv() == null) {
      errors.add("cvv_required");
    } else if (!CVV.matcher(request.cvv()).matches()) {
      errors.add("cvv_invalid");
    }

    return errors;
  }

  // A card is valid until the end of its expiry month. Compared field by field so that
  // out-of-range years (e.g. Integer.MAX_VALUE) never throw.
  private boolean isExpired(int month, int year) {
    YearMonth now = YearMonth.now(clock);
    return year < now.getYear() || (year == now.getYear() && month < now.getMonthValue());
  }
}
