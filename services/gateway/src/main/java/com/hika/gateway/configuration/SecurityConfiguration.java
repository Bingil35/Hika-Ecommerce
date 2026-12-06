package com.hika.gateway.configuration;

import com.hika.platform.core.FixtureTokens;
import com.hika.platform.reactive.ReactiveErrors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
import reactor.core.publisher.Mono;

@Configuration
public class SecurityConfiguration {
  @Bean
  SecurityWebFilterChain security(
      ServerHttpSecurity http, Environment environment, ReactiveErrors errors) {
    boolean bootstrap = environment.acceptsProfiles(Profiles.of("bootstrap"));
    boolean publicListener = environment.acceptsProfiles(Profiles.of("gateway-public"));
    boolean internalListener = environment.acceptsProfiles(Profiles.of("gateway-internal"));
    boolean fixture = environment.acceptsProfiles(Profiles.of("integration-fixture"));
    if (publicListener && internalListener) {
      throw new IllegalStateException("Gateway public/internal profiles are mutually exclusive");
    }
    FixtureTokens caller =
        fixture && internalListener
            ? new FixtureTokens(environment.getRequiredProperty("HIKA_FIXTURE_CALLER_TOKEN"))
            : null;
    http.authorizeExchange(auth -> {
      auth.pathMatchers(
              HttpMethod.GET,
              "/actuator/health",
              "/actuator/health/liveness",
              "/actuator/health/readiness")
          .permitAll();
      if (publicListener) {
        auth.pathMatchers("/internal/**").denyAll();
      }
      if (fixture && internalListener) {
        auth.pathMatchers(HttpMethod.GET, "/internal/v1/dev/marketplace/ping")
            .access((authentication, context) ->
                Mono.just(
                    new AuthorizationDecision(
                        context
                                    .getExchange()
                                    .getRequest()
                                    .getHeaders()
                                    .getOrEmpty("Authorization")
                                    .size()
                                == 1
                            && caller.matches(
                                context
                                    .getExchange()
                                    .getRequest()
                                    .getHeaders()
                                    .getFirst("Authorization")))));
      }
      if (fixture && publicListener) {
        auth.pathMatchers(
                HttpMethod.GET,
                "/api/v1/dev/identity/ping",
                "/api/v1/dev/identity/marketplace-ping")
            .permitAll();
      }
      if (bootstrap && !publicListener && !internalListener) {
        auth.pathMatchers(HttpMethod.GET, "/api/v1/dev/identity/ping").permitAll();
      }
      auth.anyExchange().denyAll();
    });
    http.httpBasic(ServerHttpSecurity.HttpBasicSpec::disable);
    http.formLogin(ServerHttpSecurity.FormLoginSpec::disable);
    http.exceptionHandling(handling ->
        handling
            .authenticationEntryPoint((exchange, exception) -> errors.write(exchange, 401))
            .accessDeniedHandler((exchange, exception) -> errors.write(exchange, 403)));
    http.csrf(
        csrf -> csrf.accessDeniedHandler((exchange, exception) -> errors.write(exchange, 403)));
    return http.build();
  }
}
