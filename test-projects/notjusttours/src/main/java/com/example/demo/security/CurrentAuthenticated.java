package com.example.demo.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Injects the current signed-in user as a {@link UserRole.AuthenticatedRole} (any concrete role —
 * admin, supplier or customer). A guest (unauthenticated) request is rejected with
 * {@code AccessDeniedException}, so use this only on routes the filter chain already requires
 * authentication for.
 *
 * <pre>{@code @GetMapping("/profile") String profile(@CurrentAuthenticated UserRole.AuthenticatedRole me) { ... }}</pre>
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface CurrentAuthenticated {
}
