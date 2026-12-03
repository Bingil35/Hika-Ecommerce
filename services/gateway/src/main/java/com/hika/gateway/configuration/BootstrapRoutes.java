package com.hika.gateway.configuration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("bootstrap")
public class BootstrapRoutes {
    @Bean
    RouteLocator bootstrapRouteLocator(
            RouteLocatorBuilder builder,
            @Value("${hika.bootstrap.identity-uri:http://127.0.0.1:8081}") String identityUri) {
        return builder.routes()
            .route("bootstrap-identity", route -> route
                .path("/api/v1/dev/identity/ping")
                .and().method("GET")
                .uri(identityUri))
            .build();
    }
}
