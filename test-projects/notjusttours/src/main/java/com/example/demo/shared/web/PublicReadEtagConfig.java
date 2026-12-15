package com.example.demo.shared.web;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.filter.ShallowEtagHeaderFilter;

/**
 * Conditional requests for the storefront's read surface: {@code ShallowEtagHeaderFilter} on
 * {@code /api/public/**} and {@code /api/frontend/**} hashes each response and answers a matching
 * {@code If-None-Match} with {@code 304} and no body. This saves egress (bandwidth is billed), not server
 * work — the response is still computed before hashing; strong {@code @Version}-based ETags on single
 * resources are the later upgrade once optimistic-locking columns exist.
 *
 * <p>Scope deliberately excludes everything else: the SSE streams (buffering would break them) live under
 * {@code /api/notifications} and {@code /api/admin}, and media bytes stream under {@code /api/media}. The
 * Stripe webhook POST inside {@code /api/public/**} gets pointlessly hashed but is tiny and unharmed.
 */
@Configuration
class PublicReadEtagConfig {

    @Bean
    FilterRegistrationBean<ShallowEtagHeaderFilter> publicReadEtagFilter() {
        FilterRegistrationBean<ShallowEtagHeaderFilter> registration =
                new FilterRegistrationBean<>(new ShallowEtagHeaderFilter());
        registration.addUrlPatterns("/api/public/*", "/api/frontend/*");
        registration.setName("publicReadEtagFilter");
        return registration;
    }
}
