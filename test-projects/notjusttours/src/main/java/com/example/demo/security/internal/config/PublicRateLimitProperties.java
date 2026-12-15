package com.example.demo.security.internal.config;

import java.nio.charset.StandardCharsets;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Enable only after verifying frontend forwarding and configuring both dedicated secrets. */
@ConfigurationProperties("app.public.rate-limit")
public record PublicRateLimitProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("") String hashKey,
        @DefaultValue("") String proofSecret,
        @DefaultValue("300") int reads,
        @DefaultValue("60") int writes,
        @DefaultValue("1200") int mediaReads,
        @DefaultValue("60") int guestRequests,
        @DefaultValue("3000") int frontendReads) {

    public PublicRateLimitProperties {
        hashKey = hashKey == null ? "" : hashKey;
        proofSecret = proofSecret == null ? "" : proofSecret;
        if (enabled) {
            for (String secret : new String[]{hashKey, proofSecret}) {
                if (secret.isBlank() || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
                    throw new IllegalArgumentException(
                            "Public rate limiting requires hashing and proof secrets of at least 32 bytes");
                }
            }
        }
        for (int limit : new int[]{reads, writes, mediaReads, guestRequests, frontendReads}) {
            if (limit < 1 || limit > 1_000_000) {
                throw new IllegalArgumentException("Public rate limits must be between 1 and 1000000");
            }
        }
    }

    @Override
    public String toString() {
        return "PublicRateLimitProperties[enabled=" + enabled
                + ", hashKey=<redacted>, proofSecret=<redacted>]";
    }
}
