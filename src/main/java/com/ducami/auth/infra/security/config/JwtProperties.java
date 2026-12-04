package com.ducami.auth.infra.security.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(String issuer, String privateKey) {

    @Override
    public String toString() {
        return "JwtProperties[issuer=" + issuer + "]";
    }
}
