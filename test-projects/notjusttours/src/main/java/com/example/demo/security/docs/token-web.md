# security — Token Service, Mapper & Web Layer Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 21 files reviewed · docs-only review, no code changed_
_Scope: `security/internal/token` (JwtTokenService), `security/internal/authority` (SecurityMapper), `security/internal/web` (AuthController, MeController, AuthCookieFactory, SessionResponse(+Assembler), GuestSignInPublisher, both argument resolvers, SecurityWebMvcConfig), module-root types (TokenService, UserRole, GuestAuthenticated, `@Current*` annotations) + `SecurityMapperFromJwtTest`, `JwtTokenServiceTest`_

**ID scheme:** `A#` for token/authority (application-side) findings, `W#` for web-layer findings; numbered sequentially across the file.

## What's already good

- **Typed guest tokens**: `JwtTokenService.readGuestId` (`security/internal/token/JwtTokenService.java:85-98`) rejects any token without `typ=guest`, so a stolen customer token can never be replayed as a guest id at cart-merge time — and `JwtTokenServiceTest.readGuestIdRejectsANonGuestToken` pins it.
- **`GuestSignInPublisher`** (`security/internal/web/GuestSignInPublisher.java:30-34`) reads the guest id only from a *verified* token and opens its own transaction precisely because `@ApplicationModuleListener` delivers AFTER_COMMIT — a subtle Modulith requirement handled correctly and documented.
- **Cookie discipline**: `AuthCookieFactory` (`security/internal/web/AuthCookieFactory.java:39-45`) is HttpOnly + `Path=/` always, `Secure` default-on with a dev-profile opt-out, SameSite configurable — and the token is never returned in a response body anywhere.
- **Anti-enumeration where it counts**: `/forgot-password` and `/resend-verification` always 204 (`AuthController.java:147-160`), with integration tests asserting the unknown-email case.
- **One session shape**: `SessionResponse` is shared by login/register/OAuth/guest and `/api/me`, so the SPA has a single model to rehydrate from.

## Findings

### Logic & correctness

#### A1 [MED] `SecurityMapper.fromJwt` crashes with 500s on signature-valid tokens with unexpected claim shapes (known NPE) ✅ Fixed 2026-07-26
- **Where:** `security/internal/authority/SecurityMapper.java:81` (`UUID.fromString(jwt.getClaimAsString("supplierId"))` — NPE when the claim is absent); also `:69` (`UUID.fromString(jwt.getSubject())` — NPE/IAE on missing or non-UUID `sub`); called unguarded from `security/internal/web/CurrentPrincipalArgumentResolver.java:74`
- **Problem:** `fromJwt` assumes every decoded token has the exact claim shape `JwtTokenService` mints today. A token that is *signature-valid* but shaped differently — e.g. a `ROLE_SUPPLIER` token without `supplierId`, or any token whose `sub` isn't a UUID — throws NPE/IAE out of the argument resolver, turning every `@Current*` endpoint into a 500 instead of 401/403. Realistic triggers: 1h-lived tokens straddling a rolling deploy that renames a claim, hand-minted ops/test tokens (the integration test's own `expiredToken()` builds a `ROLE_ADMIN`+`ROLE_SUPPLIER` token with no `supplierId`), or any second issuer sharing the key. `TokenService.resolve` (`JwtTokenService.java:107`) catches `IllegalArgumentException` but **not** NPE, so `@CurrentVisitorId` paths are also exposed. Part of CC-5 (canonical write-up: docs/README.md).
- **Fix:** parse defensively in `fromJwt`: null-check `supplierId` and `sub`, throwing a `BadJwtException`/`AccessDeniedException` ("token missing required claim") instead of falling through; have `CurrentPrincipalArgumentResolver.currentRole()` translate any mapping failure to `AccessDeniedException`, and widen `resolve()`'s catch to include NPE (or eliminate the NPE at source).
- **Effort:** S
- **Fixed as:** `fromJwt` requires `sub` and (for suppliers) `supplierId` through one `requireUuid` helper that raises `BadJwtException` — a `JwtException`, so `TokenService.resolve` already reads it as "no visitor" on the token-blind public paths (its catch also now includes `NullPointerException`, belt and braces). The argument resolver translates a mapping failure to **`InvalidBearerTokenException` → 401**, not the suggested `AccessDeniedException` → 403: the token is structurally unusable, which is the same condition an expired or malformed token reports (`UNAUTHENTICATED`), and the actionable step is identical — get a new token. A 403 would leave the client stuck with a broken token and no reason to re-authenticate. Three regression tests in `SecurityMapperFromJwtTest`.


#### W2 [MED] Logout only clears the cookie — the token stays valid for up to 1h, and guest tokens forever ✅ Fixed 2026-07-26
- **Where:** `security/internal/web/AuthController.java:170-174`; no revocation anywhere in `security/internal/token`
- **Problem:** `POST /api/auth/logout` sets an expiring cookie and nothing else. Any copy of the JWT (leaked log, XSS on a subdomain, intercepted dev traffic) remains a fully valid credential until `exp` — 1h for users, **never** for guest tokens (`JwtTokenService.java:70-82` mints no `exp`; only the 400-day cookie cap at `AuthController.java:49-53` and key rotation bound them). "Sign out" therefore does not invalidate the session server-side, which contradicts what users (and auditors) assume the button does. Part of CC-5 (canonical write-up: docs/README.md).
- **Fix:** short-term: add a `jti` claim and a Caffeine denylist checked in a custom `JwtValidator` (entries live only until `exp`, so it stays tiny). Longer-term (CC-5 direction): short-TTL access token + refresh rotation with server-side revocation.
- **Effort:** M
- **Half fixed 2026-07-26 — read this before assuming logout revokes anything.** What landed is the *lifecycle* half the execution plan asked for: `SlidingSessionFilter` re-issues the cookie once a token is more than half spent, so an active session no longer hard-stops at 60 minutes, bounded by `app.auth.session-max` (12h) since renewal copies the token's claims rather than re-reading iam. **Revocation is still open**, and sliding renewal makes it matter more, not less: a stolen cookie can now be slid forward too, so the worst-case window for a leaked token grew from ≤1h to ≤12h (set `app.auth.session-max=PT0S` to trade the UX back for the old ceiling). The `jti` + Caffeine denylist this finding proposes is unbuilt; `POST /api/auth/logout` still only clears the cookie.


#### W3 [LOW] Catch-all `IllegalArgumentException` handler turns any internal IAE into a client 400 and echoes raw exception text
- **Where:** `security/internal/web/AuthController.java:224-227`
- **Problem:** The handler exists to fold value-object rejections (`Email`/`UserPassword`/`UserName` throw IAE, including on null — verified, so missing JSON fields do get a clean 400). But it is scoped to the whole controller call tree: an IAE thrown by a deeper bug (a bad `UUID.fromString`, an enum mismatch in iam) is also reported as `400 INVALID_INPUT` with the internal message as the API contract — misclassifying server bugs as client errors and coupling response text to implementation details. CC-2 evidence: the request records (`AuthController.java:233-252`) carry no Bean Validation at all; validation is entirely constructor-side.
- **Fix:** replace the broad handler with explicit validation (Bean Validation `@Valid` on the request records, or a dedicated `InvalidInput` exception thrown by the VOs) so only intentional validation failures map to 400.
- **Effort:** M

### Organization

#### W4 [MED] Undeclared `security → customer` dependency contradicts the module's package-info and skips the Gateway convention
- **Where:** `security/internal/web/SessionResponseAssembler.java:3,21-24` (injects `com.example.demo.customer.CustomerQueries`); claim at `security/package-info.java:5-7` ("depends only on the `iam` module's public API … no cross-module coupling"); `security/internal/web/package-info.java:2-8` likewise mentions only iam
- **Problem:** The session assembler synchronously calls the customer module on every login and every `/api/me`. That is a real module dependency the module-level docs deny, and it bypasses the codebase convention that synchronous cross-module calls go through an anti-corruption `Gateway` in `internal/external`. Anyone reasoning about module coupling (or Modulith verification output) from the package-info will get it wrong. (`AuthController`'s own Javadoc at `AuthController.java:39-41` *does* admit the customer composition — the module docs just never caught up: CC-8.)
- **Fix:** either (a) update both package-infos to declare the customer dependency and accept the direct `CustomerQueries` call (it is a public API), or (b) move the call behind a small `security/internal/external/CustomerPreferencesGateway`. Option (a) is honest and cheap; (b) matches the stated convention.
- **Effort:** S (a) / M (b)

#### W5 [LOW] `access_token` cookie name and extraction logic duplicated four times
- **Where:** `security/internal/web/AuthCookieFactory.java:18`, `security/internal/config/CookieBearerTokenResolver.java:25`, `security/internal/config/DevAuthInjectionFilter.java:48`, `security/internal/web/CurrentVisitorIdArgumentResolver.java:25`; the cookie-then-bearer extraction in `CurrentVisitorIdArgumentResolver.java:56-71` re-implements `CookieBearerTokenResolver.java:39-48`
- **Problem:** Four independent `"access_token"` constants and two parallel token-extraction implementations must stay in sync by hand; renaming the cookie or changing precedence (cookie vs header) requires touching all of them, and nothing ties them together.
- **Fix:** one package-visible constant (e.g. on `AuthCookieFactory` or a tiny `AccessTokenTransport` holder shared by config+web) and a single static `extract(HttpServletRequest)` used by both the resolver and `CurrentVisitorIdArgumentResolver`.
- **Effort:** S

#### A6 [LOW] The 1h token TTL is hard-coded in three places (token, cookie, dev filter) ✅ Fixed 2026-07-26
- **Where:** `security/internal/token/JwtTokenService.java:35` (`TTL_SECONDS = 3600 // TODO: make configurable`), `security/internal/web/AuthController.java:47-48` (`USER_TOKEN_TTL` with a "keep them in sync" comment), `security/internal/config/DevAuthInjectionFilter.java:50-51`
- **Problem:** The JWT `exp` and the cookie `Max-Age` are only aligned by comment-enforced convention. If one changes without the others the failure is silent and asymmetric (cookie outliving the token → users carry a dead cookie and 401 mid-session; token outliving the cookie → sessions shorter than intended). The TODO on line 35 acknowledges it. Part of CC-5 (canonical write-up: docs/README.md).
- **Fix:** one `app.auth.token-ttl` property (a `Duration`), injected into `JwtTokenService` and `AuthCookieFactory`/`AuthController`; the dev filter reads the same bean.
- **Effort:** S
- **Fixed as:** `AuthTokenProperties` (`app.auth.token-ttl` / `session-max` / `guest-cookie-ttl`), injected into `JwtTokenService`, `AuthController` and `DevAuthConfig`. All three constants and both "keep them in sync" comments are gone; the 400-day guest cookie cap became a property in the same move.


### Readability

#### W7 [LOW] `GuestAuthenticated` / `GuestSignInPublisher` Javadoc names the wrong consumer module
- **Where:** `security/GuestAuthenticated.java:9-11` ("notably `booking`, which merges the guest's cart"), `security/internal/web/GuestSignInPublisher.java:11-12` (same claim)
- **Problem:** The actual `@ApplicationModuleListener` consumers of `GuestAuthenticated` are the `cart` module (`CartMergeListener`) and the `favorites` module (`FavoriteMergeListener`) — not `booking`. A reader tracing the guest-merge flow from the event's own docs is sent to the wrong module.
- **Fix:** update both Javadocs to name `cart` and `favorites` (or say "e.g. the cart module" without asserting the module name if it's still migrating).
- **Effort:** S

#### W8 [LOW] `@Current*` silently incompatible with frontend-key authentication — undocumented
- **Where:** `security/internal/web/CurrentPrincipalArgumentResolver.java:71-77` (only `JwtAuthenticationToken` is handled); frontend-key requests carry a `UsernamePasswordAuthenticationToken` (`security/internal/config/FrontendKeyAuthenticationFilter.java:51-53`)
- **Problem:** A `/api/frontend/**` handler that declares any `@Current*` parameter gets a 403 for every key-authenticated request (and works for admins) — a confusing, untested interaction constraint that lives nowhere in the annotations' Javadoc. On cost: the resolver re-runs `SecurityMapper.fromJwt` per annotated parameter — pure in-memory claim parsing, so no caching is warranted; the mismatch behavior (403 via `AccessDeniedException`, not 401) is the part worth documenting.
- **Fix:** one sentence in the `@Current*` Javadocs ("resolvable only for JWT-authenticated requests; the frontend-key principal is rejected 403"), or map the frontend principal to a dedicated role if frontend handlers ever need it.
- **Effort:** S

### Performance

#### W9 [LOW] Session assembly queries customer locale preferences for admins and suppliers too
- **Where:** `security/internal/web/SessionResponseAssembler.java:52-61` (the shared `authenticated(...)` path calls `preferences(id)` for every role), `:63-69`
- **Problem:** Every staff login and every staff `/api/me` performs a customer-profile lookup that by construction returns empty — a wasted query on the hottest session endpoint. Small, but free to remove.
- **Fix:** pass preferences only for `CustomerRole` (and `fromAuthenticatedUser` only when `role == CUSTOMER`), returning `null` for staff.
- **Effort:** S

### Security

#### W10 [MED] No rate limiting or lockout on the credential endpoints ✅ Fixed 2026-07-26
- **Where:** `security/internal/web/AuthController.java:85-91` (`/login`), `:75-83` (`/register`), `:147-151` (`/resend-verification`), `:157-160` (`/forgot-password`)
- **Problem:** Nothing in this module (or the chain config) throttles authentication attempts: unlimited password guesses per account (credential stuffing), unlimited verification/reset mails per address (mail-bomb + sender-reputation abuse), and unlimited guest minting (`/guest` — each new `guestId` can grow a persisted cart). The anti-enumeration 204s are good, but they don't bound attempt volume.
- **Fix:** per-IP + per-account token buckets (e.g. Bucket4j with the existing Caffeine) in front of login/forgot/resend, and an iam-side failed-attempt counter with backoff. If an edge gateway/WAF is planned to own this, record that decision here so it isn't assumed to exist.
- **Effort:** L
- **Half fixed 2026-07-26.** `AuthRateLimitFilter` bounds attempts per client per window (default 10/min, `app.auth.rate-limit.*`) on the nine credential/mail endpoints, answering `429 RATE_LIMITED` with `Retry-After`. Caffeine-backed fixed window — no Bucket4j dependency needed for a counter that resets by expiry.
- **Two deliberate gaps, both because of what they would break or claim falsely:**
  - **`/api/auth/guest` is not throttled.** It is the highest-traffic path in the app (every first visit) and the one most likely to be throttled *wrongly*: behind a proxy that does not set `X-Forwarded-For`, every visitor collapses into one bucket. W10's "unlimited guest minting" therefore stays open.
  - **The per-account counter is not built.** The client key prefers the first `X-Forwarded-For` entry (it must, or the proxy's own address buckets everyone together), and that header is client-controlled unless a trusted proxy overwrites it — so this is abuse throttling, not an authorization control. The non-evadable half is the iam-side failed-attempt counter with backoff that this finding also asks for. Recommended alongside: `server.forward-headers-strategy=FRAMEWORK`.
  - **Update 2026-09-05: the iam-side per-account half EXISTS** — `User.recordFailedLogin` counts, `MAX_FAILED_LOGINS` locks for 15 minutes, and `AuthenticateUserHandler.verify` refuses a locked account before the password check with the bcrypt work still burned (timing-masked `AccountLocked`). This note post-dated the implementation.
  - **Update 2026-09-06: the per-address mail throttle EXISTS** — `EmailSendRateLimit` (Caffeine, lowercase-email key, 5 sends per fixed 1h window) consulted by `/forgot-password` and `/resend-verification`; over the cap the answer stays 204 and nothing is sent, so the throttle is as blind as the endpoints. Closes the XFF-evadable mail-bombing axis; the IP window remains the request-rate guard.


#### W11 [LOW] Registration discloses account existence (409) — the one enumeration gap in an otherwise careful surface
- **Where:** `security/internal/web/AuthController.java:206-207` (`EMAIL_ALREADY_REGISTERED` → 409)
- **Problem:** `/forgot-password` and `/resend-verification` are deliberately enumeration-proof, but `/register` confirms whether an email has an account. This is a common, often-accepted trade-off — flagged so it's a decision, not an accident. (Login correctly returns `INVALID_CREDENTIALS` for unknown users — verified in `iam/internal/application/AuthenticateUserHandler.java:67`.)
- **Fix:** if closing it: always 201 + "check your email" (send either a verification or an "you already have an account" mail). Otherwise document the accepted trade-off in the controller Javadoc.
- **Effort:** M
- **Decision (2026-09-05): keep the 409.** The endpoint sits behind `AuthRateLimitFilter` (bounded probes per client per window), the blind-201 alternative needs a new "you already have an account" mail template plus listener plumbing, and it materially worsens legitimate UX (a user who forgot they registered gets a silent nothing instead of "sign in instead"). Accepted trade-off, recorded here so it stays a decision rather than an accident.

#### W12 [LOW] Email-verification token rides in a GET query string
- **Where:** `security/internal/web/AuthController.java:136-139` (`GET /api/auth/verify?token=…`)
- **Problem:** The raw verification token lands in server access logs, proxies, and browser history. It is single-purpose and short-lived, so impact is limited — but the POST variant (`:141-145`) already exists for the SPA.
- **Fix:** have the emailed link hit a frontend route that POSTs the token (frontend-side change to hand off), then retire the GET variant.
- **Effort:** S

## Minor items (uncurated)

- `AuthController.java:3` wildcard import `com.example.demo.iam.*` — the only one in the module; the codebase otherwise uses explicit imports.
- `security/UserRole.java:22-29` `hasPermission` has zero callers in main or test code — dead until permission checks exist (CC-1 evidence; keep it, it's the intended seam).
- `MeController` relies on the guest-satisfiable catch-all rather than an explicit rule — intended (guests get sessions), but see config-authz.md F7 for making such zones explicit.
- `CookieBearerTokenResolver` prefers cookie over `Authorization` header when both present (see config-authz.md minor items) — the same precedence is re-implemented in `CurrentVisitorIdArgumentResolver.java:56-71`, so a precedence change must touch both (W5).
