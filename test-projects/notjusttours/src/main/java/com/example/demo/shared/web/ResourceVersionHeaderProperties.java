package com.example.demo.shared.web;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Whether API responses carry the cache-version headers ({@code app.api.version-headers.*}) — see
 * {@link ResourceVersionHeaderFilter}.
 *
 * @param enabled whether the headers are written at all. On by default. It exists because this filter touches
 *                <em>every</em> {@code /api/**} response, which is the one place a cheap mistake is expensive: an
 *                off switch means a misbehaving version source can be silenced without a rollback. Turning it off
 *                does not break clients — an absent header means "unknown", so they simply fetch as they did before
 *                versioning existed.
 */
@ConfigurationProperties("app.api.version-headers")
public record ResourceVersionHeaderProperties(@DefaultValue("true") boolean enabled) {
}
