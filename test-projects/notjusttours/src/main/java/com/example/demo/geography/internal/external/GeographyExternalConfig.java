package com.example.demo.geography.internal.external;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Binds the module's external-integration properties (the Google Places lookup). */
@Configuration
@EnableConfigurationProperties(PlacesProperties.class)
class GeographyExternalConfig {
}
