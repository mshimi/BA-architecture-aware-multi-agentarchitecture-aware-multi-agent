package com.example.demo.security.internal.config;

import java.nio.charset.StandardCharsets;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("app.registration.logging")
public record RegistrationLoggingProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("") String hashKey) {

    public RegistrationLoggingProperties {
        hashKey = hashKey == null ? "" : hashKey;
        if (enabled && (hashKey.isBlank()
                || hashKey.getBytes(StandardCharsets.UTF_8).length < 32)) {
            throw new IllegalArgumentException(
                    "Registration logging requires a dedicated hashing secret of at least 32 bytes");
        }
    }

    @Override
    public String toString() {
        return "RegistrationLoggingProperties[enabled=" + enabled + ", hashKey=<redacted>]";
    }
}
