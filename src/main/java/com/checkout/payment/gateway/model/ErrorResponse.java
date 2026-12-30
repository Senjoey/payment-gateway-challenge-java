package com.checkout.payment.gateway.model;

/** Generic error body ({@code {"message": "..."}}) for 404 and 502. */
public record ErrorResponse(String message) {
}
