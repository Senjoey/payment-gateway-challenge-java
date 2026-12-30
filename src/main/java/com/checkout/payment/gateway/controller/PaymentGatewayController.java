package com.checkout.payment.gateway.controller;

import com.checkout.payment.gateway.exception.PaymentNotFoundException;
import com.checkout.payment.gateway.model.ErrorResponse;
import com.checkout.payment.gateway.model.Payment;
import com.checkout.payment.gateway.model.PostPaymentRequest;
import com.checkout.payment.gateway.model.RejectedPaymentResponse;
import com.checkout.payment.gateway.service.PaymentGatewayService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Payments API. The template used {@code @RestController("api")}, which only names the bean and
 * does not set a path, and a singular {@code /payment/{id}}; resources now live at
 * {@code /payments}.
 */
@RestController
@RequestMapping("/payments")
@Tag(name = "Payments")
public class PaymentGatewayController {

  private final PaymentGatewayService paymentGatewayService;

  public PaymentGatewayController(PaymentGatewayService paymentGatewayService) {
    this.paymentGatewayService = paymentGatewayService;
  }

  /** 201 for both Authorized and Declined: a payment was created either way (as Checkout.com). */
  @Operation(summary = "Process a card payment",
      description = "Validates the request, sends it to the acquiring bank and stores the result. "
          + "Supported currencies: USD, GBP, EUR. Amount is in minor units (100 = 1.00).")
  @ApiResponse(responseCode = "201", description = "Processed by the bank: Authorized or Declined",
      content = @Content(schema = @Schema(implementation = Payment.class)))
  @ApiResponse(responseCode = "422",
      description = "Rejected: invalid, missing or wrongly typed field(s); bank not called",
      content = @Content(schema = @Schema(implementation = RejectedPaymentResponse.class)))
  @ApiResponse(responseCode = "400",
      description = "Rejected: body is not a valid JSON object; bank not called",
      content = @Content(schema = @Schema(implementation = RejectedPaymentResponse.class)))
  @ApiResponse(responseCode = "502",
      description = "Acquiring bank unavailable; payment not stored, safe to retry",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public Payment processPayment(@RequestBody PostPaymentRequest request) {
    return paymentGatewayService.processPayment(request);
  }

  @Operation(summary = "Retrieve a previously processed payment")
  @ApiResponse(responseCode = "200", description = "Payment found",
      content = @Content(schema = @Schema(implementation = Payment.class)))
  @ApiResponse(responseCode = "404", description = "No payment with this id (or malformed id)",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @GetMapping("/{id}")
  public Payment getPaymentById(
      @Parameter(description = "Payment id (UUID) returned by POST /payments")
      @PathVariable String id) {
    // A malformed id cannot match any payment, so it is a 404 rather than a 400.
    UUID paymentId;
    try {
      paymentId = UUID.fromString(id);
    } catch (IllegalArgumentException e) {
      throw new PaymentNotFoundException(id);
    }
    return paymentGatewayService.getPaymentById(paymentId);
  }
}
