package com.ducami.auth.infra.security.config;

import com.ducami.auth.application.port.out.LoginSessionPort;
import com.ducami.common.security.jwt.JwtPayloadParser;
import com.ducami.common.security.jwt.JwtValidator;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

@Configuration
public class JwtConfig {
    @Bean
    public RSAKey signingKey(JwtProperties jwtProperties) throws Exception {
        KeyFactory rsa = KeyFactory.getInstance("RSA");
        RSAPrivateCrtKey key =
                (RSAPrivateCrtKey)
                        rsa.generatePrivate(
                                new PKCS8EncodedKeySpec(
                                        Base64.getDecoder().decode(jwtProperties.privateKey())));
        if (key.getModulus().bitLength() < 2048)
            throw new IllegalArgumentException("JWT_PRIVATE_KEY requires at least 2048 bits");
        RSAPublicKey pub =
                (RSAPublicKey)
                        rsa.generatePublic(
                                new RSAPublicKeySpec(key.getModulus(), key.getPublicExponent()));
        return new RSAKey.Builder(pub).privateKey(key).keyIDFromThumbprint().build();
    }

    @Bean
    public JWKSet publicKeys(RSAKey key) {
        return new JWKSet(key.toPublicJWK());
    }

    @Bean
    public JwtEncoder jwtEncoder(RSAKey key) {
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
    }

    @Bean
    public JwtDecoder jwtDecoder(
            RSAKey key,
            JwtProperties jwtProperties,
            LoginSessionPort sessions,
            Clock clock,
            JwtTimestampValidator timestamps,
            JwtValidator jwtValidator)
            throws Exception {
        var decoder = NimbusJwtDecoder.withPublicKey(key.toRSAPublicKey()).build();
        var tokenValidator =
                JwtValidators.createDefaultWithValidators(
                        List.of(
                                timestamps,
                                new JwtIssuerValidator(jwtProperties.issuer()),
                                jwtValidator));
        decoder.setJwtValidator(jwt -> {
            var token = tokenValidator.validate(jwt);
            if (token.hasErrors()) {
                return token;
            }
            return validateSession(jwt, sessions, clock.instant());
        });
        return decoder;
    }

    private static OAuth2TokenValidatorResult validateSession(
            Jwt jwt, LoginSessionPort sessions, Instant now) {
        var payload = JwtPayloadParser.parse(jwt);
        var currentRoles = sessions.activeRoles(payload.userId(), payload.sessionId(), now);
        var roleNames = currentRoles.stream().map(Enum::name).collect(Collectors.toSet());
        if (roleNames.equals(payload.roles())) {
            return OAuth2TokenValidatorResult.success();
        }
        return OAuth2TokenValidatorResult.failure(new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN));
    }
}
