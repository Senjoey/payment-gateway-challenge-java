package com.checkout.payment.gateway.controller;

import com.checkout.payment.gateway.exception.PaymentNotFoundException;
import com.checkout.payment.gateway.model.Payment;
import com.checkout.payment.gateway.model.PostPaymentRequest;
import com.checkout.payment.gateway.service.PaymentGatewayService;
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
public class PaymentGatewayController {

  private final PaymentGatewayService paymentGatewayService;

  public PaymentGatewayController(PaymentGatewayService paymentGatewayService) {
    this.paymentGatewayService = paymentGatewayService;
  }

  /** 201 for both Authorized and Declined: a payment was created either way (as Checkout.com). */
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public Payment processPayment(@RequestBody PostPaymentRequest request) {
    return paymentGatewayService.processPayment(request);
  }

  @GetMapping("/{id}")
  public Payment getPaymentById(@PathVariable String id) {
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
