package com.example.demo.shared.web;

import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Registers the {@link SelectedLanguageArgumentResolver} so any controller can inject the visitor's
 * {@link com.example.demo.language.Language} from the {@code lang} cookie via
 * {@link SelectedLanguage @SelectedLanguage}. Needs no collaborator — resolution is pure parsing, unlike the
 * currency resolver, which asks the {@code currency} module whether a code is actually sold.
 */
@Configuration
class SelectedLanguageWebConfig implements WebMvcConfigurer {

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new SelectedLanguageArgumentResolver());
    }
}
