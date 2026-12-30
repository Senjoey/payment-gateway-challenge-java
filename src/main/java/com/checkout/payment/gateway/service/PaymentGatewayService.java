package com.checkout.payment.gateway.service;

import com.checkout.payment.gateway.client.BankClient;
import com.checkout.payment.gateway.client.BankResponse;
import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.exception.BankUnavailableException;
import com.checkout.payment.gateway.exception.InvalidPaymentRequestException;
import com.checkout.payment.gateway.exception.PaymentNotFoundException;
import com.checkout.payment.gateway.model.Payment;
import com.checkout.payment.gateway.model.PostPaymentRequest;
import com.checkout.payment.gateway.repository.PaymentsRepository;
import com.checkout.payment.gateway.validation.PaymentRequestValidator;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class PaymentGatewayService {

  private static final Logger LOG = LoggerFactory.getLogger(PaymentGatewayService.class);

  private final PaymentRequestValidator validator;
  private final BankClient bankClient;
  private final PaymentsRepository paymentsRepository;
  private final MeterRegistry meterRegistry;

  public PaymentGatewayService(PaymentRequestValidator validator, BankClient bankClient,
      PaymentsRepository paymentsRepository, MeterRegistry meterRegistry) {
    this.validator = validator;
    this.bankClient = bankClient;
    this.paymentsRepository = paymentsRepository;
    this.meterRegistry = meterRegistry;
  }

  /**
   * Validates, sends to the bank and stores the result. Authorized and declined payments are
   * stored; rejected requests and bank failures are not (the merchant can safely retry).
   */
  public Payment processPayment(PostPaymentRequest request) {
    List<String> errors = validator.validate(request);
    if (!errors.isEmpty()) {
      countPayment(PaymentStatus.REJECTED);
      LOG.info("Payment rejected: {}", errors);
      throw new InvalidPaymentRequestException(errors);
    }

    BankResponse bankResponse;
    try {
      bankResponse = bankClient.authorize(request);
    } catch (BankUnavailableException e) {
      meterRegistry.counter("bank.failures").increment();
      throw e;
    }

    PaymentStatus status = bankResponse.authorized()
        ? PaymentStatus.AUTHORIZED
        : PaymentStatus.DECLINED;
    Payment payment = new Payment(
        UUID.randomUUID(),
        status,
        lastFour(request.cardNumber()),
        request.expiryMonth(),
        request.expiryYear(),
        request.currency(),
        request.amount());
    paymentsRepository.add(payment);

    countPayment(status);
    LOG.info("Payment {} processed: status={}, currency={}, amount={}",
        payment.id(), status.getName(), payment.currency(), payment.amount());
    return payment;
  }

  public Payment getPaymentById(UUID id) {
    LOG.debug("Retrieving payment {}", id);
    return paymentsRepository.get(id)
        .orElseThrow(() -> new PaymentNotFoundException(id.toString()));
  }

  private void countPayment(PaymentStatus status) {
    meterRegistry.counter("payments", "status", status.getName()).increment();
  }

  // String, not int: keeps leading zeros ("0123"); the template stored it as an int.
  private static String lastFour(String cardNumber) {
    return cardNumber.substring(cardNumber.length() - 4);
  }
}
