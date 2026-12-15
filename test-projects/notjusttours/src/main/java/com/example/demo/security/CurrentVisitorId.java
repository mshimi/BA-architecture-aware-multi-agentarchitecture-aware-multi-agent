package com.example.demo.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Injects the {@link java.util.UUID} id of the current visitor — a signed-in user's account id <em>or</em> a
 * guest's guest id (both are the token subject) — or {@code null} when the request carries no token at all.
 *
 * <p>Unlike {@link CurrentUser} and the specific {@code @Current*} annotations — which require an authenticated
 * principal and reject anything else with {@code AccessDeniedException} (→ 403) — this one <strong>never
 * fails</strong>. It reads the access token straight from the request (cookie, then {@code Authorization:
 * Bearer}) and resolves it via {@link TokenService}, so it also works on the <strong>token-blind
 * {@code /api/public/**}</strong> storefront reads, where the security layer ignores the token and
 * {@code @CurrentUser} cannot resolve. Use it to attribute an otherwise-anonymous storefront read to whoever is
 * browsing (guest or signed-in) — e.g. to mark which cards the visitor has liked.
 *
 * <pre>{@code @GetMapping List<Card> cards(@CurrentVisitorId UUID visitorId) { // may be null }}</pre>
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface CurrentVisitorId {
}
