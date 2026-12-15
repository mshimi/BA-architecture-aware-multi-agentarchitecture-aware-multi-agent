package com.example.demo.shared.web;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Injects the current {@link CustomerPrincipal}. A request whose principal is not a signed-in customer is
 * rejected with {@code AccessDeniedException} (→ 403), exactly as {@code security.CurrentCustomer} does.
 *
 * <pre>{@code @PostMapping void change(@CurrentCustomer CustomerPrincipal customer) { ... }}</pre>
 *
 * <p><strong>This is the {@code shared} twin of {@code com.example.demo.security.CurrentCustomer}</strong>, not
 * a replacement for it. Both read the same token claims and enforce the same contract; they run side by side.
 *
 * <p>It exists because {@code security} reads some modules ({@code customer}, for the session response's locale
 * block), so those modules cannot import {@code security} back to identify their own caller — Modulith rejects
 * the cycle. Anything in {@code shared} is safe for every module to depend on.
 *
 * <p>Modules that {@code security} does <em>not</em> read (booking, review, support, notification…) can keep
 * using the {@code security} annotation; nothing forces a migration. If this one ever does replace it, the swap
 * is an import change plus {@code UserRole.CustomerRole} → {@link CustomerPrincipal}, which carries the same
 * three values.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface CurrentCustomer {
}
