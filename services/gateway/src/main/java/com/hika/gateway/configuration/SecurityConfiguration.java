package com.hika.gateway.configuration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;

@Configuration
public class SecurityConfiguration {
    @Bean
    SecurityWebFilterChain security(ServerHttpSecurity http, Environment environment) {
        boolean bootstrap = environment.acceptsProfiles(Profiles.of("bootstrap"));
        http.authorizeExchange(auth -> {
            auth.pathMatchers(HttpMethod.GET, "/actuator/health").permitAll();
            if (bootstrap) {
                auth.pathMatchers(HttpMethod.GET, "/api/v1/dev/identity/ping").permitAll();
            }
            auth.anyExchange().denyAll();
        });
        http.httpBasic(ServerHttpSecurity.HttpBasicSpec::disable);
        http.formLogin(ServerHttpSecurity.FormLoginSpec::disable);
        return http.build();
    }
}
