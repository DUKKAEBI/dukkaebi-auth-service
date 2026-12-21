package com.ducami.auth.infra.security.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(
        @NotBlank String issuer,
        @NotBlank String privateKey,
        @NotNull @DurationMin(seconds = 1) Duration accessTokenExpiration) {

    @Override
    public String toString() {
        return "JwtProperties[issuer=" + issuer + "]";
    }
}
