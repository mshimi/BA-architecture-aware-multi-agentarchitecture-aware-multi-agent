package com.example.demo.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Injects the current {@link UserRole.GuestRole}, carrying the visitor's {@code guestId} (minted on first
 * visit and carried in a stateless guest token cookie). A request from a signed-in user is rejected with
 * {@code AccessDeniedException} — use {@link CurrentUser} for an action that serves both.
 *
 * <pre>{@code @PostMapping("/cart") String add(@CurrentGuest UserRole.GuestRole guest) { ... }}</pre>
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface CurrentGuest {
}
