package com.checkout.payment.gateway.configuration;

import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.type.LogicalType;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

@Configuration
public class ApplicationConfiguration {

  /** Timeouts are configurable (were hard-coded to 10s for both in the template). */
  @Bean
  public RestTemplate restTemplate(RestTemplateBuilder builder,
      @Value("${bank.connect-timeout}") Duration connectTimeout,
      @Value("${bank.read-timeout}") Duration readTimeout) {
    return builder
        .setConnectTimeout(connectTimeout)
        .setReadTimeout(readTimeout)
        .build();
  }

  @Bean
  public Clock clock() {
    return Clock.systemUTC();
  }

  /**
   * Strict JSON types. By default Jackson silently converts 10.5 -> 10, "100" -> 100 and
   * 2222405343248877 -> "2222405343248877"; for payments that hides client bugs (and a card
   * number or CVV sent as a number has already lost any leading zero).
   */
  @Bean
  public Jackson2ObjectMapperBuilderCustomizer strictJsonTypes() {
    return builder -> builder.postConfigurer(mapper -> {
      mapper.coercionConfigFor(LogicalType.Integer)
          .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
          .setCoercion(CoercionInputShape.String, CoercionAction.Fail)
          .setCoercion(CoercionInputShape.EmptyString, CoercionAction.Fail)
          .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail);
      mapper.coercionConfigFor(LogicalType.Textual)
          .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
          .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
          .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail);
    });
  }
}
