package com.ducami.auth.infra.security.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class JwtPropertiesTest {

    private final ApplicationContextRunner context =
            new ApplicationContextRunner().withUserConfiguration(TestConfig.class);

    @EnableConfigurationProperties(JwtProperties.class)
    static class TestConfig {}

    @ParameterizedTest
    @ValueSource(
            strings = {
                "jwt.issuer=",
                "jwt.private-key=",
                "jwt.access-token-expiration=0s",
                "jwt.access-token-expiration=999ms"
            })
    void rejectsInvalidSettingsAtStartup(String invalidSetting) {
        context.withPropertyValues(
                        "jwt.issuer=issuer",
                        "jwt.private-key=private-key",
                        "jwt.access-token-expiration=30m")
                .withPropertyValues(invalidSetting)
                .run(app ->
                        assertThat(app)
                                .hasFailed()
                                .getFailure()
                                .hasRootCauseInstanceOf(BindValidationException.class));
    }

    @Test
    void requiresLifetime() {
        context.withPropertyValues("jwt.issuer=issuer", "jwt.private-key=private-key")
                .run(app ->
                        assertThat(app)
                                .hasFailed()
                                .getFailure()
                                .hasRootCauseInstanceOf(BindValidationException.class));
    }

    @Test
    void acceptsOneSecondWithoutLoggingTheKey() {
        context.withPropertyValues(
                        "jwt.issuer=issuer",
                        "jwt.private-key=private-key",
                        "jwt.access-token-expiration=1s")
                .run(app -> {
                    var properties = app.getBean(JwtProperties.class);
                    assertThat(properties.accessTokenExpiration()).isEqualTo(Duration.ofSeconds(1));
                    assertThat(properties.toString()).doesNotContain(properties.privateKey());
                });
    }
}
