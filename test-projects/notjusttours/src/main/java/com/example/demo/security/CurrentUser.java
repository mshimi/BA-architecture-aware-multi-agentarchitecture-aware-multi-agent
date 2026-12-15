package com.example.demo.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Injects the current actor as the base {@link UserRole} — the signed-in
 * {@link UserRole.AuthenticatedRole} when present, otherwise a {@link UserRole.GuestRole} carrying the
 * visitor's per-session {@code guestId}. Never {@code null}.
 *
 * <p>Use this when an action serves both guests and signed-in users alike (e.g. a cart). For a specific
 * role, prefer the narrower annotations ({@link CurrentAuthenticated}, {@link CurrentAdmin},
 * {@link CurrentSupplier}, {@link CurrentCustomer}, {@link CurrentGuest}).
 *
 * <pre>{@code @GetMapping("/cart") String cart(@CurrentUser UserRole actor) { ... }}</pre>
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface CurrentUser {
}
