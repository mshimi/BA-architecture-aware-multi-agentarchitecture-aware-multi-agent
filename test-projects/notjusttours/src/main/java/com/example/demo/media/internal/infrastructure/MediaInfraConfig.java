package com.example.demo.media.internal.infrastructure;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the media module's infrastructure configuration. Mirrors {@code iam}'s {@code IamInfraConfig}: the
 * properties record is bound here rather than by a global scan, so the module owns its own configuration surface.
 */
@Configuration
@EnableConfigurationProperties(MediaStorageProperties.class)
class MediaInfraConfig {
}
