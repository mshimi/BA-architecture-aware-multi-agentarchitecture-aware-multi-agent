/**
 * Application security composition — the cross-cutting Spring Security policy that guards every
 * module's HTTP endpoints.
 *
 * <p>A technical module (not a domain one): it depends only on the {@code iam} module's public API
 * (the authenticated principal) and references other modules' routes as string matchers, never their
 * code, so there is no cross-module coupling.
 *
 * <p>Public API (this package): the stateless delivery-edge capability exposed as an interface —
 * {@link com.example.demo.security.TokenService} (stateless API / JWT) — plus the
 * {@link com.example.demo.security.UserRole} authorization model. Everything else (the API filter
 * chain, JWT signing, role→authority mapping, and the interface implementation) is hidden under
 * {@code internal}.
 *
 * <h2>Shape</h2>
 * Deliberately NOT the standard {@code internal/{application,domain,...}} anatomy: security has no domain
 * aggregate to persist — it is edge machinery. {@code internal} splits by concern instead:
 * {@code authority} (principal mapping), {@code token} (JWT mint/resolve), {@code config} (the filter
 * chains and dev auth injection), {@code web} (session endpoints and argument resolvers).
 */
package com.example.demo.security;