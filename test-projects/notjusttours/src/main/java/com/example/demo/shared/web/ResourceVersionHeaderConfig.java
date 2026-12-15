package com.example.demo.shared.web;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/**
 * Registers {@link ResourceVersionHeaderFilter} across the whole API surface.
 *
 * <p>Scoped to {@code /api/*} — the same servlet-pattern style {@link PublicReadEtagConfig} uses — rather than to the
 * storefront reads alone. That is deliberate: stamping every API response means a client picks up a content change
 * from whatever call it was already making (its launch bootstrap, a cart read), so checking freshness never costs a
 * request of its own. Three short headers is well under a hundred bytes.
 *
 * <p>Ordered ahead of the ETag filter, which takes the {@code RegistrationBean} default of
 * {@link Ordered#LOWEST_PRECEDENCE}, so this one sits outside it and its headers are on the response before a
 * {@code 304} can short-circuit the body.
 *
 * <p>It still sits <em>behind</em> Spring Security, whose chain registers far earlier, so a request that is turned
 * away never reaches this filter and a {@code 401} or {@code 403} carries no version. That is the right way round —
 * a caller denied the data is told nothing about it — and costs clients nothing, since the public read surface they
 * cache is reachable anonymously.
 */
@Configuration
@EnableConfigurationProperties(ResourceVersionHeaderProperties.class)
class ResourceVersionHeaderConfig {

    @Bean
    FilterRegistrationBean<ResourceVersionHeaderFilter> resourceVersionHeaderFilter(
            ObjectProvider<ResourceVersionSource> sources, ResourceVersionHeaderProperties properties) {

        List<ResourceVersionSource> resolved = sources.orderedStream().toList();
        rejectDuplicateHeaders(resolved);

        FilterRegistrationBean<ResourceVersionHeaderFilter> registration =
                new FilterRegistrationBean<>(new ResourceVersionHeaderFilter(resolved));
        registration.addUrlPatterns("/api/*");
        registration.setName("resourceVersionHeaderFilter");
        registration.setOrder(Ordered.LOWEST_PRECEDENCE - 100);
        registration.setEnabled(properties.enabled());
        return registration;
    }

    /**
     * Two sources claiming one header name would mean the second silently overwrote the first, and the losing
     * surface would report a version that moves for reasons unrelated to it — a stale-cache bug that only shows up
     * as clients mysteriously refetching. Cheaper to refuse to start.
     */
    private static void rejectDuplicateHeaders(List<ResourceVersionSource> sources) {
        Set<String> seen = new HashSet<>();
        for (ResourceVersionSource source : sources) {
            if (!seen.add(source.headerName())) {
                throw new IllegalStateException(
                        "Two ResourceVersionSource beans claim the header " + source.headerName());
            }
        }
    }
}
