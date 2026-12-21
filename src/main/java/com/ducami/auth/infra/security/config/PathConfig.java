package com.ducami.auth.infra.security.config;

import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.stereotype.Component;

@Component
public class PathConfig {

    public void configure(HttpSecurity http) {
        http.authorizeHttpRequests(auth ->
                auth.requestMatchers(
                                HttpMethod.GET,
                                "/actuator/health",
                                "/actuator/health/**",
                                "/actuator/info")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/.well-known/jwks.json")
                        .permitAll()
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/auth/sign-up",
                                "/api/v1/auth/sign-in",
                                "/api/v1/auth/availability",
                                "/api/v1/auth/email-codes",
                                "/api/v1/auth/email-codes/verify",
                                "/api/v1/auth/refresh",
                                "/api/v1/auth/login-id-recovery",
                                "/api/v1/auth/password-reset-requests",
                                "/api/v1/auth/password-resets")
                        .permitAll()
                        .anyRequest()
                        .authenticated());
    }
}
