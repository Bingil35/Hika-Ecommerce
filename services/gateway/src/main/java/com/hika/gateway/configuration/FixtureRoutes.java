package com.hika.gateway.configuration;

import com.hika.platform.core.FixtureTokens;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;

@Configuration(proxyBeanMethods = false)
@Profile("integration-fixture")
public class FixtureRoutes {
  @Bean
  @Profile("gateway-public & !gateway-internal")
  RouteLocator publicFixtureRoutes(
      RouteLocatorBuilder builder, @Value("${hika.gateway.identity-uri}") String identityUri) {
    return builder
        .routes()
        .route(
            "fixture-public-identity",
            route ->
                route
                    .path("/api/v1/dev/identity/ping", "/api/v1/dev/identity/marketplace-ping")
                    .and()
                    .method("GET")
                    .uri(identityUri))
        .build();
  }

  @Bean
  @Profile("gateway-internal & !gateway-public")
  RouteLocator internalFixtureRoutes(
      RouteLocatorBuilder builder,
      @Value("${hika.gateway.marketplace-uri}") String marketplaceUri,
      @Value("${HIKA_FIXTURE_UPSTREAM_TOKEN}") String token) {
    var upstream = new FixtureTokens(token);
    return builder
        .routes()
        .route(
            "fixture-identity-marketplace",
            route ->
                route
                    .path("/internal/v1/dev/marketplace/ping")
                    .and()
                    .method("GET")
                    .filters(filters ->
                        filters.setRequestHeader(HttpHeaders.AUTHORIZATION, upstream.bearer()))
                    .uri(marketplaceUri))
        .build();
  }
}
