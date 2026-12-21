package com.ducami.auth.infra.security.config;

import com.ducami.auth.infra.security.jwt.JwtSessionValidator;
import com.ducami.common.security.jwt.JwtValidator;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

@Configuration(proxyBeanMethods = false)
public class JwtConfig {

    @Bean
    public RSAKey signingKey(JwtProperties properties)
            throws GeneralSecurityException, JOSEException, IOException {
        KeyFactory rsa = KeyFactory.getInstance("RSA");
        var privateKeySpec = readPrivateKey(properties.privateKey());
        var privateKey = (RSAPrivateCrtKey) rsa.generatePrivate(privateKeySpec);
        if (privateKey.getModulus().bitLength() < 2048) {
            throw new IllegalArgumentException("JWT_PRIVATE_KEY requires at least 2048 bits");
        }

        var publicKeySpec =
                new RSAPublicKeySpec(privateKey.getModulus(), privateKey.getPublicExponent());
        var publicKey = (RSAPublicKey) rsa.generatePublic(publicKeySpec);

        // The same public key produces the same kid across restarts.
        return new RSAKey.Builder(publicKey).privateKey(privateKey).keyIDFromThumbprint().build();
    }

    private PKCS8EncodedKeySpec readPrivateKey(String source) throws IOException {
        String encoded =
                source.startsWith("file:")
                        ? Files.readString(Path.of(source.substring("file:".length()))).strip()
                        : source;
        return new PKCS8EncodedKeySpec(Base64.getDecoder().decode(encoded));
    }

    @Bean
    public JWKSet publicKeys(RSAKey signingKey) {
        return new JWKSet(signingKey.toPublicJWK());
    }

    @Bean
    public JwtEncoder jwtEncoder(RSAKey signingKey) {
        var signingKeys = new JWKSet(signingKey);
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(signingKeys));
    }

    @Bean
    public JwtDecoder jwtDecoder(
            RSAKey signingKey,
            JwtProperties properties,
            JwtTimestampValidator timestampValidator,
            JwtValidator jwtValidator,
            JwtSessionValidator sessionValidator)
            throws JOSEException {
        var decoder =
                NimbusJwtDecoder.withPublicKey(signingKey.toRSAPublicKey())
                        .signatureAlgorithm(SignatureAlgorithm.RS256)
                        .build();

        var issuerValidator = new JwtIssuerValidator(properties.issuer());
        var claimsValidator =
                JwtValidators.createDefaultWithValidators(
                        List.of(timestampValidator, issuerValidator, jwtValidator));
        decoder.setJwtValidator(validateClaimsThenSession(claimsValidator, sessionValidator));
        return decoder;
    }

    private OAuth2TokenValidator<Jwt> validateClaimsThenSession(
            OAuth2TokenValidator<Jwt> claimsValidator, JwtSessionValidator sessionValidator) {
        // Skip Redis and database lookups for invalid tokens.
        return jwt -> {
            var result = claimsValidator.validate(jwt);
            return result.hasErrors() ? result : sessionValidator.validate(jwt);
        };
    }
}
