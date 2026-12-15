package com.example.demo.iam.internal.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jwt.SignedJWT;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import org.junit.jupiter.api.Test;

/**
 * The minted Apple client secret, verified the way Apple would: the ES256 signature checks out against
 * the key's public half, the header names the key id, and the claims say who is asking ({@code iss} =
 * team, {@code sub} = client) of whom ({@code aud} = appleid) for how long (five minutes — nothing to
 * rotate, nothing to expire in a config store).
 */
class AppleClientSecretFactoryTest {

    private static final Instant NOW = Instant.parse("2026-09-06T12:00:00Z");

    private static KeyPair p256() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        return generator.generateKeyPair();
    }

    private static String pem(KeyPair pair) {
        return "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder().encodeToString(pair.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n";
    }

    @Test
    void mintsASecretAppleWouldAccept() throws Exception {
        KeyPair pair = p256();
        AppleClientSecretFactory factory = new AppleClientSecretFactory(
                "TEAM123", "KEY456", pem(pair), Clock.fixed(NOW, ZoneOffset.UTC));

        assertThat(factory.configured()).isTrue();
        SignedJWT jwt = SignedJWT.parse(factory.mint("com.notjusttours.web"));

        assertThat(jwt.verify(new ECDSAVerifier((ECPublicKey) pair.getPublic()))).isTrue();
        assertThat(jwt.getHeader().getKeyID()).isEqualTo("KEY456");
        assertThat(jwt.getHeader().getAlgorithm().getName()).isEqualTo("ES256");
        assertThat(jwt.getJWTClaimsSet().getIssuer()).isEqualTo("TEAM123");
        assertThat(jwt.getJWTClaimsSet().getSubject()).isEqualTo("com.notjusttours.web");
        assertThat(jwt.getJWTClaimsSet().getAudience()).containsExactly("https://appleid.apple.com");
        assertThat(jwt.getJWTClaimsSet().getExpirationTime().toInstant())
                .isEqualTo(NOW.plusSeconds(300));
    }

    @Test
    void anAbsentTrioMeansNotConfiguredAndMintingRefuses() {
        AppleClientSecretFactory factory = new AppleClientSecretFactory(
                "", "", "", Clock.fixed(NOW, ZoneOffset.UTC));

        assertThat(factory.configured()).isFalse();
        assertThatExceptionOfType(IllegalStateException.class)
                .isThrownBy(() -> factory.mint("whoever"));
    }

    @Test
    void aGarbageKeyFailsAtConstructionNotAtAUsersSignIn() {
        assertThatExceptionOfType(IllegalStateException.class)
                .isThrownBy(() -> new AppleClientSecretFactory(
                        "TEAM123", "KEY456", "-----BEGIN PRIVATE KEY-----\nnot-a-key\n-----END PRIVATE KEY-----",
                        Clock.fixed(NOW, ZoneOffset.UTC)));
    }
}
