package com.example.demo.security.internal.config;

import java.nio.charset.StandardCharsets;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Per-account allowances per minute. Enable only after configuring a dedicated hashing secret. */
@ConfigurationProperties("app.account.rate-limit")
public record AccountRateLimitProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("") String hashKey,
        @DefaultValue("300") int customerReads,
        @DefaultValue("60") int customerWrites,
        @DefaultValue("600") int operatorReads,
        @DefaultValue("120") int operatorWrites,
        @DefaultValue("1200") int mediaReads,
        @DefaultValue("30") int streamConnections,
        @DefaultValue("10") int credentialChanges,
        @DefaultValue("300") int guestReads,
        @DefaultValue("60") int guestWrites,
        @DefaultValue("3000") int serviceReads,
        @DefaultValue("600") int serviceWrites) {

    public AccountRateLimitProperties {
        hashKey = hashKey == null ? "" : hashKey;
        if (enabled && (hashKey.isBlank()
                || hashKey.getBytes(StandardCharsets.UTF_8).length < 32)) {
            throw new IllegalArgumentException(
                    "Enabled account rate limiting requires a dedicated hash key of at least 32 bytes");
        }
        for (int limit : new int[]{customerReads, customerWrites, operatorReads,
                operatorWrites, mediaReads, streamConnections, credentialChanges,
                guestReads, guestWrites, serviceReads, serviceWrites}) {
            if (limit < 1 || limit > 1_000_000) {
                throw new IllegalArgumentException("Account rate limits must be between 1 and 1000000");
            }
        }
    }

    @Override
    public String toString() {
        return "AccountRateLimitProperties[enabled=" + enabled + ", hashKey=<redacted>]";
    }
}
