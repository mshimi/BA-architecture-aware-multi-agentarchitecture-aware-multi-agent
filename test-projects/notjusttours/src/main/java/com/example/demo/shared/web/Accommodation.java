package com.example.demo.shared.web;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Injects the visitor's selected accommodation from the {@code ACC} cookie as an {@link AccommodationSelection}.
 * The cookie value is {@code <prefix>_<uuid>} — {@code H_<uuid>} for a hotel (a geography {@code Location}) and
 * {@code C_<uuid>} for a city.
 *
 * <p>The resolved argument is {@code null} when the cookie is absent or malformed (unknown prefix, missing
 * separator, invalid UUID). Declare the parameter as {@code Optional<AccommodationSelection>} to receive
 * {@link java.util.Optional#empty()} instead of {@code null}.
 *
 * <pre>{@code
 * @GetMapping
 * List<Card> list(@Accommodation AccommodationSelection acc) {          // acc may be null
 *     ...
 * }
 *
 * @GetMapping
 * List<Card> list(@Accommodation Optional<AccommodationSelection> acc) { // never null
 *     ...
 * }
 * }</pre>
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Accommodation {
}