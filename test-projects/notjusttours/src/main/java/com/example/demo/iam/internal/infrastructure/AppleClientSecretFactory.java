package com.example.demo.iam.internal.infrastructure;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.security.KeyFactory;
import java.security.interfaces.ECPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Mints Apple's client secret — which is not a secret string at all but a short-lived ES256 JWT signed
 * with the team's {@code .p8} key ({@code iss} = team id, {@code sub} = client id,
 * {@code aud} = appleid.apple.com, {@code kid} in the header). A pre-generated one expires within six
 * months and then every Apple sign-in dies, which is exactly the trap the old TODO named; minting per
 * exchange (sub-millisecond) leaves nothing to rotate and nothing to expire.
 *
 * <p>The key arrives as PEM PKCS#8 text through configuration (a Secret Manager value, never a file in
 * the repo). All three properties blank = not configured; {@link #configured()} answers false and the
 * adapter falls back to the static {@code client-secret}, so environments that supplied one keep working.
 */
@Component
class AppleClientSecretFactory {

    /** Comfortably above clock skew, well under Apple's 6-month cap — nothing clings to this token. */
    private static final Duration VALIDITY = Duration.ofMinutes(5);
    private static final String AUDIENCE = "https://appleid.apple.com";

    private final String teamId;
    private final String keyId;
    private final ECPrivateKey privateKey;
    private final Clock clock;

    AppleClientSecretFactory(@Value("${iam.oauth.apple.team-id:}") String teamId,
                             @Value("${iam.oauth.apple.key-id:}") String keyId,
                             @Value("${iam.oauth.apple.private-key:}") String privateKeyPem,
                             Clock clock) {
        this.teamId = teamId == null ? "" : teamId.trim();
        this.keyId = keyId == null ? "" : keyId.trim();
        this.privateKey = this.teamId.isEmpty() || this.keyId.isEmpty() || privateKeyPem == null
                || privateKeyPem.isBlank() ? null : parseKey(privateKeyPem);
        this.clock = clock;
    }

    /** Whether the signing trio is present — false falls the adapter back to the static secret. */
    boolean configured() {
        return privateKey != null;
    }

    /** A fresh client-secret JWT for {@code clientId} (the Services ID the exchange runs under). */
    String mint(String clientId) {
        if (!configured()) {
            throw new IllegalStateException("Apple client-secret signing is not configured");
        }
        Instant now = clock.instant();
        try {
            SignedJWT jwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.ES256).keyID(keyId).type(JOSEObjectType.JWT).build(),
                    new JWTClaimsSet.Builder()
                            .issuer(teamId)
                            .subject(clientId)
                            .audience(AUDIENCE)
                            .issueTime(Date.from(now))
                            .expirationTime(Date.from(now.plus(VALIDITY)))
                            .build());
            jwt.sign(new ECDSASigner(privateKey));
            return jwt.serialize();
        } catch (com.nimbusds.jose.JOSEException e) {
            throw new IllegalStateException("Could not sign the Apple client secret", e);
        }
    }

    /** PEM PKCS#8 ({@code -----BEGIN PRIVATE KEY-----}) → the EC key Apple issued. Fails at startup, loudly. */
    private static ECPrivateKey parseKey(String pem) {
        try {
            String base64 = pem.replace("-----BEGIN PRIVATE KEY-----", "")
                    .replace("-----END PRIVATE KEY-----", "")
                    .replaceAll("\\s", "");
            byte[] der = Base64.getDecoder().decode(base64);
            return (ECPrivateKey) KeyFactory.getInstance("EC")
                    .generatePrivate(new PKCS8EncodedKeySpec(der));
        } catch (Exception e) {
            throw new IllegalStateException(
                    "iam.oauth.apple.private-key is not a readable PKCS#8 EC key", e);
        }
    }
}
