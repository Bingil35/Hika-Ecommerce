package com.hika.marketplace.configuration;

import com.hika.platform.servlet.ServletErrors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfiguration {
  @Bean
  SecurityFilterChain security(HttpSecurity http, ServletErrors errors, Environment environment)
      throws Exception {
    http.authorizeHttpRequests(auth -> {
      auth.requestMatchers(
              HttpMethod.GET,
              "/actuator/health",
              "/actuator/health/liveness",
              "/actuator/health/readiness")
          .permitAll();
      if (environment.acceptsProfiles(Profiles.of("integration-fixture"))) {
        auth.requestMatchers(HttpMethod.GET, "/internal/v1/dev/marketplace/ping").permitAll();
      }
      auth.anyRequest().denyAll();
    });
    http.httpBasic(AbstractHttpConfigurer::disable);
    http.formLogin(AbstractHttpConfigurer::disable);
    http.exceptionHandling(handling ->
        handling
            .authenticationEntryPoint(
                (request, response, exception) -> errors.write(request, response, 401))
            .accessDeniedHandler(
                (request, response, exception) -> errors.write(request, response, 403)));
    return http.build();
  }
}
