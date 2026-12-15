package com.example.demo.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Injects the current {@link UserRole.SupplierRole} (which carries the linked {@code supplierId} scoping
 * what they may act on). A request whose principal is not a supplier is rejected with
 * {@code AccessDeniedException}.
 *
 * <pre>{@code @GetMapping("/supplier") String home(@CurrentSupplier UserRole.SupplierRole supplier) { ... }}</pre>
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface CurrentSupplier {
}
