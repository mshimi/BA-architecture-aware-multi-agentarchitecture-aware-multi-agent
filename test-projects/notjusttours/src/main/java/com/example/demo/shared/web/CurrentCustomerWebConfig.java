package com.example.demo.shared.web;

import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Registers the {@link CurrentCustomerArgumentResolver} so any controller can inject the signed-in
 * {@link CustomerPrincipal} via {@link CurrentCustomer @CurrentCustomer} without depending on {@code security}.
 *
 * <p>Sits alongside {@code security}'s own resolver registration; the two claim different annotation types, so
 * both can be active with no ambiguity.
 */
@Configuration
class CurrentCustomerWebConfig implements WebMvcConfigurer {

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new CurrentCustomerArgumentResolver());
    }
}
