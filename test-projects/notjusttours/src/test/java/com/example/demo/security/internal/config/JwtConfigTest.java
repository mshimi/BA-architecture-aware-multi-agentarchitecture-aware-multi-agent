package com.example.demo.security.internal.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.ResourceLoader;

/**
 * The key-pair loading modes of {@link JwtConfig}: generate-and-persist on first start (dev), reload the
 * same pair on the next start (sessions survive restarts), and fail fast when persistent keys are
 * required but missing (prod).
 */
class JwtConfigTest {

    private final JwtConfig config = new JwtConfig();
    private final ResourceLoader resources = new DefaultResourceLoader();

    @Test
    void generatesPersistsAndReloadsTheSameKeyPair(@TempDir Path dir) {
        String privateLocation = "file:" + dir.resolve("jwt-private.pem");
        String publicLocation = "file:" + dir.resolve("jwt-public.pem");

        KeyPair first = config.jwtKeyPair(privateLocation, publicLocation, true, resources);
        assertThat(Files.exists(dir.resolve("jwt-private.pem"))).isTrue();
        assertThat(Files.exists(dir.resolve("jwt-public.pem"))).isTrue();

        // A second startup must load the persisted pair, not mint a new one — that is what keeps
        // never-expiring guest tokens valid across restarts.
        KeyPair second = config.jwtKeyPair(privateLocation, publicLocation, true, resources);
        assertThat(second.getPublic().getEncoded()).isEqualTo(first.getPublic().getEncoded());
        assertThat(second.getPrivate().getEncoded()).isEqualTo(first.getPrivate().getEncoded());
    }

    @Test
    void failsFastWhenKeysAreConfiguredButMissingAndGenerationIsOff(@TempDir Path dir) {
        String privateLocation = "file:" + dir.resolve("missing-private.pem");
        String publicLocation = "file:" + dir.resolve("missing-public.pem");

        assertThatThrownBy(() -> config.jwtKeyPair(privateLocation, publicLocation, false, resources))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("missing-private.pem");
    }

    @Test
    void failsFastWhenOnlyOneLocationIsConfigured() {
        assertThatThrownBy(() -> config.jwtKeyPair("file:only-private.pem", "", true, resources))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must be configured together");
    }
}
