package com.example.demo.iam.internal.infrastructure;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Infrastructure beans the iam module owns so it stays self-contained and testable in isolation: the
 * {@link PasswordEncoder} for email-account passwords. The {@code Clock} bean this class used to own
 * moved to the shared {@code TimeConfig} (its generic name in the global bean namespace was a collision
 * waiting to happen — this module's own docs asked for the move); iam keeps injecting it as before.
 * Also activates the {@link OAuthClientProperties} binding for the OAuth identity client.
 */
@Configuration
@EnableConfigurationProperties(OAuthClientProperties.class)
class IamInfraConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}