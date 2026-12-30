package com.checkout.payment.gateway.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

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
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PaymentGatewayServiceTest {

  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-12-15T10:00:00Z"), ZoneOffset.UTC);

  private BankClient bankClient;
  private PaymentsRepository repository;
  private SimpleMeterRegistry meterRegistry;
  private PaymentGatewayService service;

  @BeforeEach
  void setUp() {
    bankClient = mock(BankClient.class);
    repository = mock(PaymentsRepository.class);
    meterRegistry = new SimpleMeterRegistry();
    service = new PaymentGatewayService(
        new PaymentRequestValidator(CLOCK), bankClient, repository, meterRegistry);
  }

  private static PostPaymentRequest validRequest(String cardNumber) {
    return new PostPaymentRequest(cardNumber, 4, 2027, "GBP", 100L, "123");
  }

  private double paymentsCounter(String status) {
    return meterRegistry.get("payments").tag("status", status).counter().count();
  }

  @Test
  void authorizedPaymentIsStoredAndReturned() {
    PostPaymentRequest request = validRequest("2222405343248877");
    when(bankClient.authorize(request)).thenReturn(new BankResponse(true, "auth-code"));

    Payment payment = service.processPayment(request);

    assertThat(payment.id()).isNotNull();
    assertThat(payment.status()).isEqualTo(PaymentStatus.AUTHORIZED);
    assertThat(payment.cardNumberLastFour()).isEqualTo("8877");
    assertThat(payment.expiryMonth()).isEqualTo(4);
    assertThat(payment.expiryYear()).isEqualTo(2027);
    assertThat(payment.currency()).isEqualTo("GBP");
    assertThat(payment.amount()).isEqualTo(100L);
    verify(repository).add(payment);
    assertThat(paymentsCounter("Authorized")).isEqualTo(1.0);
  }

  @Test
  void declinedPaymentIsStoredAndReturned() {
    PostPaymentRequest request = validRequest("2222405343248878");
    when(bankClient.authorize(request)).thenReturn(new BankResponse(false, ""));

    Payment payment = service.processPayment(request);

    assertThat(payment.status()).isEqualTo(PaymentStatus.DECLINED);
    verify(repository).add(payment);
    assertThat(paymentsCounter("Declined")).isEqualTo(1.0);
  }

  @Test
  void lastFourKeepsLeadingZero() {
    PostPaymentRequest request = validRequest("4111111111110123");
    when(bankClient.authorize(request)).thenReturn(new BankResponse(true, "auth-code"));

    assertThat(service.processPayment(request).cardNumberLastFour()).isEqualTo("0123");
  }

  @Test
  void invalidRequestIsRejectedWithoutCallingBankOrStoring() {
    PostPaymentRequest request = new PostPaymentRequest("123", 4, 2027, "GBP", 100L, "123");

    assertThatThrownBy(() -> service.processPayment(request))
        .isInstanceOfSatisfying(InvalidPaymentRequestException.class,
            e -> assertThat(e.getErrorCodes()).containsExactly("card_number_invalid"));

    verifyNoInteractions(bankClient);
    verify(repository, never()).add(any());
    assertThat(paymentsCounter("Rejected")).isEqualTo(1.0);
  }

  @Test
  void bankFailurePropagatesAndNothingIsStored() {
    PostPaymentRequest request = validRequest("2222405343248870");
    when(bankClient.authorize(request)).thenThrow(new BankUnavailableException("down", null));

    assertThatThrownBy(() -> service.processPayment(request))
        .isInstanceOf(BankUnavailableException.class);

    verify(repository, never()).add(any());
    assertThat(meterRegistry.get("bank.failures").counter().count()).isEqualTo(1.0);
  }

  @Test
  void existingPaymentIsReturnedById() {
    Payment stored = new Payment(UUID.randomUUID(), PaymentStatus.AUTHORIZED, "8877", 4, 2027,
        "GBP", 100L);
    when(repository.get(stored.id())).thenReturn(Optional.of(stored));

    assertThat(service.getPaymentById(stored.id())).isEqualTo(stored);
  }

  @Test
  void unknownPaymentIdThrowsNotFound() {
    UUID id = UUID.randomUUID();
    when(repository.get(id)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getPaymentById(id))
        .isInstanceOf(PaymentNotFoundException.class);
  }
}
