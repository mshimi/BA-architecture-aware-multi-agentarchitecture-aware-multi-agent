package com.example.demo.security.internal.config;

import java.nio.charset.StandardCharsets;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Enable only after verifying the actual ingress appends the selected client-IP entry. */
@ConfigurationProperties("app.integration.cooldown")
public record IntegrationCooldownProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("") String hashKey,
        @DefaultValue("0") int forwardedIpPositionFromRight) {

    public IntegrationCooldownProperties {
        hashKey = hashKey == null ? "" : hashKey;
        if (forwardedIpPositionFromRight < 0 || forwardedIpPositionFromRight > 8) {
            throw new IllegalArgumentException("Forwarded IP position must be between 0 and 8");
        }
        if (enabled && (forwardedIpPositionFromRight == 0 || hashKey.isBlank()
                || hashKey.getBytes(StandardCharsets.UTF_8).length < 32)) {
            throw new IllegalArgumentException(
                    "Integration cooldown requires a verified forwarded-IP position "
                            + "and a dedicated hashing secret of at least 32 bytes");
        }
    }

    @Override
    public String toString() {
        return "IntegrationCooldownProperties[enabled=" + enabled
                + ", hashKey=<redacted>, forwardedIpPositionFromRight="
                + forwardedIpPositionFromRight + "]";
    }
}
