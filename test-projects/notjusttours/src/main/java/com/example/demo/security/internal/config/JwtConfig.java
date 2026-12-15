package com.example.demo.security.internal.config;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * JWT signing setup for the API: the {@link JwtEncoder} (issuing) and {@link JwtDecoder} (validating)
 * over an RSA key pair.
 *
 * <p>The key pair is loaded from PEM files when {@code app.jwt.private-key} / {@code app.jwt.public-key}
 * are configured (any Spring resource location: {@code file:}, {@code classpath:}, …) so issued tokens —
 * in particular the never-expiring guest tokens — survive restarts and can be validated by every
 * instance. Without that config a key pair is generated in memory as a dev-only fallback, with a loud
 * warning: every restart then invalidates all outstanding tokens.
 */
@Configuration
public class JwtConfig {

    private static final Logger log = LoggerFactory.getLogger(JwtConfig.class);

    @Bean
    public KeyPair jwtKeyPair(@Value("${app.jwt.private-key:}") String privateKeyLocation,
                              @Value("${app.jwt.public-key:}") String publicKeyLocation,
                              @Value("${app.jwt.generate-if-missing:false}") boolean generateIfMissing,
                              ResourceLoader resourceLoader) {
        boolean hasPrivate = !privateKeyLocation.isBlank();
        boolean hasPublic = !publicKeyLocation.isBlank();
        if (hasPrivate != hasPublic) {
            throw new IllegalStateException(
                    "app.jwt.private-key and app.jwt.public-key must be configured together (only one was set)");
        }
        if (!hasPrivate) {
            log.warn("No app.jwt.private-key/public-key configured - generating an EPHEMERAL RSA key pair. "
                    + "Every restart invalidates ALL outstanding tokens, including never-expiring guest "
                    + "sessions. Configure persistent PEM keys for any shared or production environment.");
            return generatedKeyPair();
        }
        Resource privateKeyPem = resourceLoader.getResource(privateKeyLocation);
        Resource publicKeyPem = resourceLoader.getResource(publicKeyLocation);
        if (generateIfMissing && !privateKeyPem.exists() && !publicKeyPem.exists()) {
            // Dev convenience (app.jwt.generate-if-missing, on in the dev profile): first startup creates the
            // pair at the configured file: locations, later startups load it — sessions survive restarts
            // without any manual openssl step. Production leaves the flag off and fails fast on missing keys.
            return generateAndPersist(privateKeyPem, publicKeyPem, privateKeyLocation, publicKeyLocation);
        }
        try (InputStream privateKey = privateKeyPem.getInputStream();
             InputStream publicKey = publicKeyPem.getInputStream()) {
            return new KeyPair(
                    RsaKeyConverters.x509().convert(publicKey),
                    RsaKeyConverters.pkcs8().convert(privateKey));
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("Failed to load the JWT RSA key pair from '" + privateKeyLocation
                    + "' / '" + publicKeyLocation + "'", e);
        }
    }

    private static KeyPair generateAndPersist(Resource privatePem, Resource publicPem,
                                              String privateLocation, String publicLocation) {
        KeyPair pair = generatedKeyPair();
        try {
            Path privatePath = privatePem.getFile().toPath();
            Path publicPath = publicPem.getFile().toPath();
            if (privatePath.getParent() != null) {
                Files.createDirectories(privatePath.getParent());
            }
            if (publicPath.getParent() != null) {
                Files.createDirectories(publicPath.getParent());
            }
            Files.writeString(privatePath, pem("PRIVATE KEY", pair.getPrivate().getEncoded()));
            Files.writeString(publicPath, pem("PUBLIC KEY", pair.getPublic().getEncoded()));
            log.info("Generated a new JWT RSA key pair and persisted it to {} / {} - "
                    + "tokens now survive restarts", privateLocation, publicLocation);
            return pair;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to persist the generated JWT key pair to '"
                    + privateLocation + "' / '" + publicLocation + "'", e);
        }
    }

    /** DER bytes as a PEM block ({@code PKCS#8} private / {@code X.509} public — what the loaders expect). */
    private static String pem(String type, byte[] der) {
        String base64 = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(der);
        return "-----BEGIN " + type + "-----\n" + base64 + "\n-----END " + type + "-----\n";
    }

    /** Ephemeral in-memory key pair — the dev fallback used when no PEM locations are configured. */
    public static KeyPair generatedKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("RSA key pair generation failed", e);
        }
    }

    @Bean
    public JwtEncoder jwtEncoder(KeyPair keyPair) {
        RSAKey rsaKey = new RSAKey.Builder((RSAPublicKey) keyPair.getPublic())
                .privateKey((RSAPrivateKey) keyPair.getPrivate())
                .keyID(UUID.randomUUID().toString())
                .build();
        JWKSource<SecurityContext> jwkSource = new ImmutableJWKSet<>(new JWKSet(rsaKey));
        return new NimbusJwtEncoder(jwkSource);
    }

    /**
     * The decoder every token read goes through — so its validators ARE the platform's token policy:
     * signature (the decoder itself), timestamps + {@code iss} (a second issuer sharing the key must not
     * pass), and the session-revocation cut ({@link SessionRevocationValidator} — logout, password change
     * and account disabling end sessions server-side, not just in the browser's cookie jar).
     */
    @Bean
    public JwtDecoder jwtDecoder(KeyPair keyPair, com.example.demo.iam.SessionRevocation revocation) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey((RSAPublicKey) keyPair.getPublic()).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer("notjusttours"),
                new com.example.demo.security.internal.token.SessionRevocationValidator(revocation)));
        return decoder;
    }
}
