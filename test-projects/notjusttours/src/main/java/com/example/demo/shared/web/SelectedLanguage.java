package com.example.demo.shared.web;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Injects the language the visitor is browsing in into a controller method parameter of type
 * {@link com.example.demo.language.Language}. Resolved from the {@code lang} cookie the storefront sets, falling
 * back to the browser's {@code Accept-Language} when the cookie is absent.
 *
 * <p><strong>Unlike {@link SelectedCurrency @SelectedCurrency}, this can be {@code null}</strong> (or an empty
 * {@code Optional<Language>}), and deliberately so: currency has a base currency to fall back on, whereas the
 * {@code language} module defines no default, and "we do not know" is genuinely different from "English". A
 * caller that stores this — signup seeding a {@code CustomerProfile}, say — must be able to record silence as
 * silence rather than as a preference the visitor never expressed.
 *
 * <p>Declare the parameter as {@code Optional<Language>} where the distinction matters, or as a plain
 * {@code Language} and null-check it.
 *
 * <p>The resolver never writes the cookie back. The storefront owns the visitor's language choice; guessing one
 * from {@code Accept-Language} and persisting it as though they had chosen it would overwrite that.
 *
 * <p>A pure marker (no module dependency); resolution is provided by {@link SelectedLanguageArgumentResolver}.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface SelectedLanguage {
}
