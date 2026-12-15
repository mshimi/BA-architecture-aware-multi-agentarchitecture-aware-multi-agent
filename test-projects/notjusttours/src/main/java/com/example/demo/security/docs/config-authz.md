# security — Filter Chain, Authorization Rules & Key Config Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 20 files reviewed · docs-only review, no code changed_
_Scope: `security/internal/config` (ApiSecurityConfig, CookieBearerTokenResolver, CsrfCookieFilter, FrontendKeyAuthenticationFilter, ApiAuthErrorHandlers, JwtConfig, DevAuthConfig, DevAuthInjectionFilter) + `security/internal/authorization` (ApiSecurityRules SPI + 9 `api/*Rules`) + `JwtConfigTest`, `ApiSecurityIntegrationTest`_

**ID scheme:** `F#` for all findings in this file (config + authorization are one cohesive area), numbered sequentially.

## What's already good

- **`ApiSecurityRules` SPI** (`security/internal/authorization/ApiSecurityRules.java`) is a genuinely nice open/closed design: each API zone contributes its own ordered matcher component, `ApiSecurityConfig.java:58-61` sorts and applies them, then adds the catch-all — new zones never touch the security config.
- **Token-blind prefixes** in `CookieBearerTokenResolver.java:28-37` solve a real failure mode (a stale/rotated-key cookie 401-ing users out of sign-in and blanking the public storefront) — and `ApiSecurityIntegrationTest.java:134-148` pins exactly that behavior as a regression test.
- **`FrontendKeyAuthenticationFilter.java:59-62`** compares the shared key with `MessageDigest.isEqual` (constant-time), falls through unauthenticated on mismatch, and a blank secret disables the mechanism entirely — all the right instincts for a shared-secret header.
- **`ApiAuthErrorHandlers`** replaces the resource-server's empty-body 401/403 with the app's `{code,message}` JSON, guards `response.isCommitted()`, and deliberately avoids an `ObjectMapper` dependency for fixed constants.
- **`JwtConfigTest`** covers all three key modes (generate-and-persist, reload-same-pair, fail-fast on missing) — the reload assertion is precisely what keeps never-expiring guest tokens alive across restarts.

## Findings

### Logic & correctness

#### F1 [LOW] Three rules share order 15, contradicting the SPI's own ordering contract
- **Where:** `security/internal/authorization/api/FrontendApiRules.java:23`, `CartApiRules.java:23`, `MediaApiRules.java:25`; contract at `security/internal/authorization/ApiSecurityRules.java:15-16`
- **Problem:** `ApiSecurityRules` documents "More specific paths must use a lower order so they are evaluated before broader ones", but Frontend, Cart and Media all return 15. `authorizeHttpRequests` matchers are first-match-wins in registration order, and the relative order of equal-`getOrder()` beans is unspecified (bean-registration order). Today the three matchers are disjoint (`/api/frontend/**`, `/api/cart/**`, `GET /api/media/**`) so nothing breaks — but the tie silently voids the contract the moment any two matchers overlap.
- **Fix:** give every rule a unique order (e.g. Frontend 12, Cart 14, Media 15) and add one sentence to the `ApiSecurityRules` Javadoc stating that orders must be unique. Optionally assert uniqueness in `ApiSecurityConfig` when sorting.
- **Effort:** S

#### F2 [LOW] Raw `getRequestURI()` prefix matching breaks under a servlet context path
- **Where:** `security/internal/config/CookieBearerTokenResolver.java:35`, `FrontendKeyAuthenticationFilter.java:47`, `DevAuthInjectionFilter.java:64`
- **Problem:** All three filters match `request.getRequestURI().startsWith("/api/...")`. `getRequestURI()` includes the context path, so deploying the app under anything but `/` silently disables the token-blind exemption, the frontend-key filter, and dev injection (fail direction differs per filter: the resolver would start authenticating tokens on `/api/auth/**` — reintroducing the stale-cookie lockout the class exists to prevent). Traversal/semicolon tricks are already blocked by `StrictHttpFirewall`, so this is a deployment-portability bug, not an authz bypass.
- **Fix:** match on `request.getRequestURI().substring(request.getContextPath().length())`, or use `PathPatternRequestMatcher` instances instead of string prefixes.
- **Effort:** S

### Organization

#### F3 [LOW] `FrontendKeyAuthenticationFilter` is registered twice (servlet container + security chain)
- **Where:** `security/internal/config/FrontendKeyAuthenticationFilter.java:30` (`@Component`), `ApiSecurityConfig.java:56` (`addFilterBefore`)
- **Problem:** A `Filter` bean is auto-registered by Spring Boot as a global servlet filter for **all** requests, in addition to the explicit `addFilterBefore` inside the `/api/**` chain. Only `OncePerRequestFilter`'s already-filtered attribute prevents double execution, and the auto-registered instance runs on non-`/api` paths where no security chain exists at all. Harmless today (its own URI guard bails out), but it is exactly the kind of accidental global filter that bites when the guard logic changes.
- **Fix:** add a `FilterRegistrationBean<FrontendKeyAuthenticationFilter>` with `setEnabled(false)` (the standard idiom for chain-managed filter beans), or drop `@Component` and construct it inside the config.
- **Effort:** S

### Security

#### F4 [MED] Everything outside `/api/**` has no security filter chain at all
- **Where:** `security/internal/config/ApiSecurityConfig.java:43-46` (the only `SecurityFilterChain` in the codebase, `@Order(1)`, `securityMatcher("/api/**")`)
- **Problem:** Defining this bean makes Boot's default chain back off, and no other chain exists — so any request not matching `/api/**` passes through `FilterChainProxy` with **zero** Spring Security processing: no authentication, no security headers (`X-Content-Type-Options`, `Cache-Control`, HSTS), no firewall-backed authorization. Verified current exposure is small — every controller maps under `/api/**`, there is no actuator dependency and no static resources, so only Boot's `/error` endpoint is reachable — but the posture is "insecure by default for anything new": a future controller, actuator addition, or static handler outside `/api` ships completely unprotected and no test would notice.
- **Fix:** add a second chain `@Order(2)` with `securityMatcher("/**")` that applies default headers and `authorize.requestMatchers("/error").permitAll().anyRequest().denyAll()`. One extra bean; the existing chain is untouched.
- **Effort:** S

#### F5 [MED] Blanket CSRF exemption on `/api/auth/**`: bodyless endpoints are cross-site invocable; JSON endpoints rely on an implicit defense ✅ Fixed 2026-07-26
- **Where:** `security/internal/config/ApiSecurityConfig.java:52`; bodyless endpoints at `security/internal/web/AuthController.java:126-133` (`POST /api/auth/guest`) and `:170-174` (`POST /api/auth/logout`)
- **Problem:** The comment claims auth endpoints "cannot be usefully forged", but two of them can, today: `/guest` and `/logout` take no request body, so a plain cross-site `<form method=post>` succeeds (SameSite=Lax means the victim's cookie is *not sent*, so `/guest` mints a **fresh** guest and its `Set-Cookie` **overwrites** the victim's `access_token` — forced logout for a signed-in user, or silent cart/favorites detach for a guest whose ids hang off the old `guestId`; `/logout` is a plain forced-logout). The JSON endpoints (`/login`, `/register`, OAuth) are currently protected only *implicitly*: `@RequestBody` JSON rejects form content types and there is no CORS config, so a login-CSRF attempt dies on content type or preflight. That protection evaporates the day someone adds a permissive CORS mapping or a form-encoded variant.
- **Fix:** narrow the exemption: keep `/api/public/payments/**` (signature-verified webhook — correct) and, if desired, the credentialed JSON logins; require the `X-XSRF-TOKEN` double-submit on `/guest` and `/logout` (the `XSRF-TOKEN` cookie is already set on every response by `CsrfCookieFilter`, so the SPA only has to echo it — an API-contract change to hand off to the frontend, not implement there).
- **Effort:** M
- **Fixed as:** the exemption is now an explicit list of the nine JSON endpoints plus `/api/public/payments/**`; `/api/auth/logout` is protected unconditionally. **`/api/auth/guest` is protected behind a property**, `app.auth.csrf-exempt-guest-bootstrap`, which ships `true` (today's behaviour). Not timidity: the double-submit token can only be echoed by a client that already holds the `XSRF-TOKEN` cookie, and a first-time visitor may not — in which case bootstrap fails and *every new visitor loses their cart*. Whether that happens depends on frontend behaviour this repo cannot observe, so the secure setting is one property away and documented, rather than shipped blind and reverted. Logout is different: by then the cookie always exists, and a stale client merely gets a 403 on sign-out. `AuthEndpointHardeningTest` runs with the property **false**, so the protection itself is tested and flipping it later is not an untested change.


#### F6 [MED] Ephemeral JWT key fallback is warn-only — a misconfigured production boots with self-invalidating keys
- **Where:** `security/internal/config/JwtConfig.java:59-63`
- **Problem:** When `app.jwt.private-key`/`public-key` are blank (the committed default — `application.properties:59-60` maps them to env vars with empty fallbacks), the app logs a warning and generates an in-memory pair. In any non-dev environment this means: every restart 401s all users and permanently orphans every "never-expiring" guest session (carts lost), and any multi-instance deployment cannot validate tokens minted by a sibling instance. A log line is the only signal. The Javadoc itself calls it "a dev-only fallback" — but nothing enforces dev-only.
- **Fix:** fail fast when the `dev` profile is not active and no key locations are configured (inject `Environment`, `throw IllegalStateException` instead of `log.warn`), or gate the fallback behind an explicit `app.jwt.allow-ephemeral=true`.
- **Effort:** S

#### F7 [MED] The `anyRequest().authenticated()` catch-all is guest-satisfiable — unlisted zones are effectively public-with-attribution
- **Where:** `security/internal/config/ApiSecurityConfig.java:60`; unlisted zones today: `/api/me` (MeController), `/api/favorites` (favorites module), `/api/track` (catalog)
- **Problem:** Anyone can mint a valid `ROLE_GUEST` token with an unauthenticated `POST /api/auth/guest`, so `authenticated()` is not a meaningful barrier — it is "public, but attributed". For `/api/me`, `/api/favorites` and `/api/track` that happens to match intent (guests are first-class there), but it is nowhere stated, and any *future* zone added without an `ApiSecurityRules` component silently lands in this weakest-but-one bucket instead of being denied. The config's Javadoc ("every request must carry a valid Bearer JWT", `ApiSecurityConfig.java:21`) reads as stronger than what the guest bootstrap makes true.
- **Fix:** add explicit rules for the zones that intentionally serve guests (e.g. a `MiscApiRules` with `requestMatchers("/api/me", "/api/favorites/**", "/api/track/**").hasAnyRole("GUEST","CUSTOMER", ...)`) and change the fallback to `denyAll()` so every new zone must opt in; at minimum, document the guest-satisfiable semantics on the catch-all. Cite: a genuinely missing role rule on a concrete endpoint would be CC-1 territory — here the exposure is deliberate-looking but implicit.
- **Effort:** M

#### F8 [LOW] JWT validation is signature + timestamps only — the minted `iss` claim is never checked
- **Where:** `security/internal/config/JwtConfig.java:135-137`; issuer minted at `security/internal/token/JwtTokenService.java:55`
- **Problem:** `NimbusJwtDecoder.withPublicKey(...).build()` installs only the default timestamp validator (60s clock skew — fine). Every token sets `issuer("notjusttours")` but no `JwtIssuerValidator` checks it, and no `aud` claim exists at all. With a dedicated key pair the practical risk is low, but if the key were ever shared (staging↔prod, or a second service signing with the same pair), any of its tokens — with whatever `authorities` claim it wrote — would be accepted verbatim here (the converter at `ApiSecurityConfig.java:81-89` grants claims as authorities with no prefix filtering).
- **Fix:** `decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer("notjusttours"))`; consider minting + validating an `aud` of e.g. `njt-api`.
- **Effort:** S

#### F9 [LOW] Dev auth injection could add a loopback guard as a second tripwire
- **Where:** `security/internal/config/DevAuthConfig.java:29,59-61`, `DevAuthInjectionFilter.java:64-71`
- **Problem:** The backdoor is well-contained (dev profile **and** explicit `app.dev.inject-auth` required; token-blind paths untouched; loud startup warning), but the committed default active profile is `dev` (`application.properties:5`), so the *bean* exists on any deployment that forgets `SPRING_PROFILES_ACTIVE` — one property away from every request being a full-permission admin (`DevAuthInjectionFilter.java:121-124` grants `EnumSet.allOf(AdminPermission.class)`).
- **Fix:** in `doFilterInternal`, additionally require a loopback/RFC1918 `request.getRemoteAddr()` before injecting; refuse (fail startup) if `inject-auth` is set while any non-dev profile is also active.
- **Effort:** S

## Minor items (uncurated)

- `JwtConfig.java:96-97` writes the private-key PEM with default file permissions (world-readable on POSIX); dev-only path, but `Files.writeString` + `PosixFilePermissions` (owner-only) would cost two lines.
- `DevAuthInjectionFilter.java:68` RSA-signs a fresh JWT on every request — dev-only, but caching the token for its TTL would keep local request latency flat.
- `JwtConfig.java:128` mints a random `keyID` per startup; the decoder ignores `kid`, so it's harmless, but a stable kid derived from the key would make token headers comparable across restarts.
- `ApiSecurityConfig.java:49` uses the plain `CsrfTokenRequestAttributeHandler` (not the BREACH-protecting `Xor` default) — the documented SPA trade-off; worth one Javadoc line saying it's deliberate.
- `CookieBearerTokenResolver.java:39-47` prefers the cookie over an explicit `Authorization` header when both are present; tests/tools sending a header while a browser cookie exists get the cookie silently — consider header-first or documenting precedence.

## Notes for the root summary

- `app.assets.cache-max-age-days` (`application.properties:38`) has no consumer anywhere in `src/main/java` — dead config, likely left from a server-rendered era.
- `favorites/internal/web/FavoriteExcursionController` reads the raw `Jwt` authorities claim instead of the `@CurrentUser`/`UserRole` model its sibling modules use (its own Javadoc admits it) — a convention deviation to flag in the favorites review.
