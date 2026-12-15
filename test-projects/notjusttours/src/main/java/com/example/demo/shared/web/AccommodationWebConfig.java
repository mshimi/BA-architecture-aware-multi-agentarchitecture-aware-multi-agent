package com.example.demo.shared.web;

import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Registers the {@link AccommodationArgumentResolver} so any controller can inject the visitor's
 * {@link AccommodationSelection} from the {@code ACC} cookie via {@link Accommodation @Accommodation}.
 */
@Configuration
class AccommodationWebConfig implements WebMvcConfigurer {

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new AccommodationArgumentResolver());
    }
}
