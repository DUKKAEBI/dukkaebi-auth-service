package com.ducami.auth.infra.security.jwt;

import static org.assertj.core.api.Assertions.assertThat;

import com.ducami.auth.application.port.out.AccessTokenPort;
import com.ducami.auth.domain.model.UserRoleType;
import com.ducami.auth.infra.security.config.JwtConfig;
import com.ducami.auth.infra.security.config.JwtProperties;
import com.ducami.common.security.jwt.JwtPayloadParser;
import com.ducami.common.security.jwt.JwtValidator;
import java.security.KeyPairGenerator;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

class JwtProviderTest {

    @Test
    void issuedTokensUseTheConfiguredLifetimeAndPublishedSigningKey() throws Exception {
        var rsa = KeyPairGenerator.getInstance("RSA");
        rsa.initialize(2048);
        var privateKey =
                Base64.getEncoder().encodeToString(rsa.generateKeyPair().getPrivate().getEncoded());
        var lifetime = Duration.ofMinutes(5);
        var properties = new JwtProperties("https://auth.example.test", privateKey, lifetime);
        var config = new JwtConfig();
        var key = config.signingKey(properties);
        var issuedAt = Instant.parse("2026-12-01T00:00:00Z");
        var clock = Clock.fixed(issuedAt, ZoneOffset.UTC);
        AccessTokenPort provider = new JwtProvider(properties, config.jwtEncoder(key), clock);
        var publicKey = config.publicKeys(key).getKeyByKeyId(key.getKeyID()).toRSAKey();
        var decoder = NimbusJwtDecoder.withPublicKey(publicKey.toRSAPublicKey()).build();
        decoder.setJwtValidator(new JwtValidator(clock));
        var sessionId = UUID.randomUUID();
        var roles = Set.of(UserRoleType.ADMIN, UserRoleType.MEMBER);

        var token = decoder.decode(provider.createAccessToken(42L, roles, sessionId));
        var next = decoder.decode(provider.createAccessToken(42L, roles, sessionId));

        assertThat(token.getHeaders())
                .containsEntry("alg", "RS256")
                .containsEntry("kid", publicKey.getKeyID());
        assertThat(token.getIssuer().toString()).isEqualTo(properties.issuer());
        assertThat(token.getAudience()).containsExactly("dukkaebi-api");
        assertThat(token.getIssuedAt()).isEqualTo(issuedAt);
        assertThat(token.getExpiresAt()).isEqualTo(issuedAt.plus(lifetime));
        assertThat(token.getId()).isNotBlank();
        assertThat(next.getId()).isNotBlank().isNotEqualTo(token.getId());

        var payload = JwtPayloadParser.parse(token);
        assertThat(payload.userId()).isEqualTo(42L);
        assertThat(payload.sessionId()).isEqualTo(sessionId);
        assertThat(payload.roles()).containsExactlyInAnyOrder("MEMBER", "ADMIN");
        assertThat(JwtPayloadParser.parse(next)).isEqualTo(payload);
    }
}
