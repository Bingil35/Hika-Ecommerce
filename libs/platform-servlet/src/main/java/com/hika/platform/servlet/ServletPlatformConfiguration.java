package com.hika.platform.servlet;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
public class ServletPlatformConfiguration {
  @Bean
  ServletErrors servletErrors(JsonMapper mapper) {
    return new ServletErrors(mapper);
  }

  @Bean
  ServletErrorAdvice servletErrorAdvice(ServletErrors errors) {
    return new ServletErrorAdvice(errors);
  }

  @Bean
  ServletCorrelationFilter servletCorrelationFilter(
      @Value("${spring.application.name}") String service,
      @Value("${HIKA_ENVIRONMENT:local}") String environment) {
    return new ServletCorrelationFilter(service, environment);
  }
}
