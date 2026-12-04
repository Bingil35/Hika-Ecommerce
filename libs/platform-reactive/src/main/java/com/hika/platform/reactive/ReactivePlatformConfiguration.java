package com.hika.platform.reactive;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
public class ReactivePlatformConfiguration {
  @Bean
  ReactiveErrors reactiveErrors(JsonMapper mapper) {
    return new ReactiveErrors(mapper);
  }

  @Bean
  ReactiveErrorHandler reactiveErrorHandler(ReactiveErrors errors) {
    return new ReactiveErrorHandler(errors);
  }

  @Bean
  ReactiveCorrelationFilter reactiveCorrelationFilter(
      @Value("${spring.application.name}") String service,
      @Value("${HIKA_ENVIRONMENT:local}") String environment) {
    return new ReactiveCorrelationFilter(service, environment);
  }
}
