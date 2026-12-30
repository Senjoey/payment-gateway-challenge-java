package com.checkout.payment.gateway.model;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.util.UUID;

/**
 * A processed payment: stored in the repository and returned by both POST and GET.
 *
 * <p>Replaces the template's identical {@code PostPaymentResponse} / {@code GetPaymentResponse}.
 * Storage and API shapes are the same today, so one type is enough; split into an entity and a
 * DTO once storage needs fields the merchant must not see (e.g. bank authorization code).
 * Holds only the last four digits - never the full card number or CVV (PCI DSS).
 */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record Payment(
    UUID id,
    PaymentStatus status,
    String cardNumberLastFour,
    int expiryMonth,
    int expiryYear,
    String currency,
    long amount) {
}
