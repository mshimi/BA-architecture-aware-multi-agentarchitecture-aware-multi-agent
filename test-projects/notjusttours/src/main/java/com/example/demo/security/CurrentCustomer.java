package com.example.demo.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Injects the current {@link UserRole.CustomerRole}. A request whose principal is not a customer is
 * rejected with {@code AccessDeniedException}.
 *
 * <pre>{@code @GetMapping("/bookings") String bookings(@CurrentCustomer UserRole.CustomerRole customer) { ... }}</pre>
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface CurrentCustomer {
}
