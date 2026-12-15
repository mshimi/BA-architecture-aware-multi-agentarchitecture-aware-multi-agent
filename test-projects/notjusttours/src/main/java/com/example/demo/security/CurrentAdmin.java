package com.example.demo.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Injects the current {@link UserRole.AdminRole}. A request whose principal is not an admin is rejected
 * with {@code AccessDeniedException} — within {@code /admin/**} (which the filter chain already gates on
 * {@code ROLE_ADMIN}) this always succeeds.
 *
 * <pre>{@code @GetMapping("/admin") String dashboard(@CurrentAdmin UserRole.AdminRole admin) { ... }}</pre>
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface CurrentAdmin {
}
