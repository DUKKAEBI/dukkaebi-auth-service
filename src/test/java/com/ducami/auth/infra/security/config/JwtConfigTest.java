package com.ducami.auth.infra.security.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.time.Duration;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JwtConfigTest {

    @Test
    void fileAndEnvironmentValueUseTheSameSigningKey(@TempDir Path directory) throws Exception {
        var properties = generateProperties();
        var keyFile = directory.resolve("jwt.key");
        Files.writeString(keyFile, properties.privateKey() + "\n");
        var fromFile =
                new JwtProperties(
                        properties.issuer(), "file:" + keyFile, properties.accessTokenExpiration());
        var config = new JwtConfig();

        assertThat(config.signingKey(fromFile).toPublicJWK())
                .isEqualTo(config.signingKey(properties).toPublicJWK());
    }

    @Test
    void missingKeyFileDoesNotGenerateAnotherKey(@TempDir Path directory) {
        var path = directory.resolve("jwt.key");
        var properties = new JwtProperties("issuer", "file:" + path, Duration.ofMinutes(30));

        assertThatThrownBy(() -> new JwtConfig().signingKey(properties))
                .isInstanceOf(NoSuchFileException.class);
        assertThat(path).doesNotExist();
    }

    @Test
    void reloadingTheSameKeyPreservesTheKeyIdAndPublishesOnlyThePublicKey() throws Exception {
        var properties = generateProperties();
        var original = new JwtConfig().signingKey(properties);
        var restarted = new JwtConfig();
        var reloaded = restarted.signingKey(properties);
        var published = restarted.publicKeys(reloaded).getKeyByKeyId(original.getKeyID());

        assertThat(reloaded.getKeyID()).isNotBlank().isEqualTo(original.getKeyID());
        assertThat(published).isEqualTo(original.toPublicJWK());
        assertThat(published.isPrivate()).isFalse();
        assertThat(restarted.signingKey(generateProperties()).getKeyID())
                .isNotEqualTo(original.getKeyID());
    }

    private JwtProperties generateProperties() throws Exception {
        var rsa = KeyPairGenerator.getInstance("RSA");
        rsa.initialize(2048);
        var privateKey = rsa.generateKeyPair().getPrivate().getEncoded();
        return new JwtProperties(
                "https://auth.example.test",
                Base64.getEncoder().encodeToString(privateKey),
                Duration.ofMinutes(30));
    }
}
