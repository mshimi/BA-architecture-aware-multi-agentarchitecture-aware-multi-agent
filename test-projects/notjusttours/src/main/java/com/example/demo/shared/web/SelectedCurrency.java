package com.example.demo.shared.web;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Injects the visitor's <strong>display currency</strong> into a controller method parameter of type
 * {@link com.example.demo.shared.domain.money.Currency}. It is resolved from the {@code currency} cookie and
 * <strong>validated to be an active sales currency</strong> — if the cookie is missing, unknown, or names a
 * currency that is not currently sold, it falls back to the default (base) currency, so the injected value is
 * <strong>never {@code null}</strong>. When the value had to be corrected, the resolver writes the resolved code
 * back as the {@code currency} cookie on the response.
 *
 * <p>A pure marker (no module dependency); the resolution + validation is provided by the {@code currency} module.
 * Mirrors {@link Accommodation @Accommodation}.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface SelectedCurrency {
}
