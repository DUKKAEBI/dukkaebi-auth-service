package com.ducami.auth.adapter.out.redis;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.Assert;

@ConfigurationProperties("auth.refresh-token")
public record RefreshTokenProperties(Duration expiration) {

    public RefreshTokenProperties {
        Assert.isTrue(
                expiration != null && expiration.toSeconds() >= 1 && expiration.getNano() == 0,
                "Refresh token expiration must be a positive whole number of seconds");
    }
}
