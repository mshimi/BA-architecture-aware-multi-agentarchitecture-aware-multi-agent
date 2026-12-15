# security — Module Review (README)
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 45 files reviewed (41 main + 4 test) · docs-only review, no code changed_

Companion docs: [config-authz.md](config-authz.md) (filter chain, CSRF, authorization rules, frontend key, dev backdoor, JWT keys) · [token-web.md](token-web.md) (JwtTokenService, SecurityMapper, auth/session web layer).

> **Canonical cross-cutting home:** this module owns the authoritative write-ups for **CC-1 (authorization)**, **CC-5 (token lifecycle)** and **CC-6 (committed dev secrets / config ownership)** — see [Cross-cutting items](#cross-cutting-items-affecting-this-module). Other modules' docs reference these, not the reverse.

## Purpose

A technical (non-domain) module that owns the delivery-edge security of the whole API: the single Spring Security resource-server chain guarding `/api/**`, JWT minting/validation behind the public `TokenService` interface, the sealed `UserRole` principal model with the `@Current*` argument-resolver family every controller uses, and the auth/session HTTP edge itself (`/api/auth/**`, `/api/me`). Called implicitly by every module (chain + resolvers) and explicitly by catalog's storefront tracking (`TokenService.resolve` via `@CurrentVisitorId`). It consumes `iam`'s authentication use cases and (undeclared — see token-web.md W4) `customer`'s `CustomerQueries` for session locale preferences, and publishes one event, `GuestAuthenticated`, consumed by the `cart` and `favorites` modules to merge a guest's data into the account they sign in with.

## Current-state map

```
security/                          public API: TokenService, UserRole (sealed: Admin/Supplier/Customer/Guest),
├── @Current* annotations (6)        GuestAuthenticated event, @CurrentUser/-Admin/-Supplier/-Customer/
├── package-info.java                -Guest/-Authenticated/-VisitorId
└── internal/
    ├── authority/  SecurityMapper           iam user ↔ UserRole ↔ authorities ↔ JWT claims (all 3 mappings)
    ├── authorization/  ApiSecurityRules SPI + api/ 9 rule beans (table below)
    ├── config/     ApiSecurityConfig        the ONE SecurityFilterChain (@Order(1), /api/**)
    │               CookieBearerTokenResolver, CsrfCookieFilter, FrontendKeyAuthenticationFilter,
    │               ApiAuthErrorHandlers, JwtConfig (RSA PEM / generate / ephemeral),
    │               DevAuthConfig + DevAuthInjectionFilter (dev-profile only)
    ├── token/      JwtTokenService          mint user (1h) + guest (no exp) tokens; readGuestId; resolve
    └── web/        AuthController (/api/auth/**), MeController (/api/me), AuthCookieFactory,
                    SessionResponse(+Assembler), GuestSignInPublisher, 2 argument resolvers, MVC config
```

Stateless: no aggregates, no persistence, no queries layer, no audience sub-packages (single web package). Error handling is inline `@ExceptionHandler`s in `AuthController` plus the chain-level `ApiAuthErrorHandlers` — no module `@RestControllerAdvice`. Tests: 3 focused unit-test classes + 1 `@SpringBootTest` MockMvc integration class (19 tests).

### Filter chain (text diagram)

```
request
  │  (dev profile + app.dev.inject-auth only) DevAuthInjectionFilter — HIGHEST_PRECEDENCE,
  │      wraps request with a freshly signed admin/customer access_token cookie
  ▼
FilterChainProxy
  ├── matches /api/**  →  apiSecurityFilterChain  @Order(1)  [ApiSecurityConfig.java:42-75]
  │     1. CSRF: CookieCsrfTokenRepository (XSRF-TOKEN, readable) + plain request handler;
  │        ignored for /api/auth/** and /api/public/payments/**        [:47-52]
  │     2. CsrfCookieFilter — forces the XSRF-TOKEN cookie to be written every response [:53]
  │     3. FrontendKeyAuthenticationFilter — X-Frontend-Key (constant-time) → ROLE_FRONTEND,
  │        /api/frontend/** only, before the bearer filter               [:56]
  │     4. BearerTokenAuthenticationFilter — CookieBearerTokenResolver: access_token cookie,
  │        else Authorization: Bearer; TOKEN-BLIND on /api/auth/**, /api/public/**
  │        (token ignored there, valid or not)                          [:63]
  │        JWT → authorities claim read VERBATIM (no prefix added)      [:81-89]
  │     5. authorizeHttpRequests — ApiSecurityRules beans sorted by getOrder(), then
  │        anyRequest().authenticated()  ← guest-satisfiable            [:58-61]
  │     6. 401/403 → ApiAuthErrorHandlers JSON ({code,message})         [:62-73]
  │     STATELESS — no HTTP session ever created                        [:57]
  │
  ├── matches /internal/cron/** → cronSecurityFilterChain @Order(4) [CronSecurityConfig.java]
  │     CronKeyFilter — X-Cron-Key (constant-time) vs app.cron.secret → ROLE_CRON; blank secret
  │     = fail-closed (everything 401s). STATELESS, no CSRF. Cloud Scheduler's surface only.
  │
  └── everything else → fallbackDenyAllChain @Order(100) denies it
      (the diagram above predates the actuator @Order(0), api-docs @Order(2) and GYG @Order(3)
      chains — see config-authz.md for the full set)
```

### Authorization rule table

| Order | Bean (`internal/authorization/api/`) | Matcher | Access |
|---|---|---|---|
| 10 | `PublicApiRules` | `/api/auth/**`, `/api/public/**` | permitAll |
| 15 | `FrontendApiRules` | `/api/frontend/**` | ROLE_FRONTEND or ROLE_ADMIN |
| 15 | `CartApiRules` | `/api/cart/**` | ROLE_GUEST or ROLE_CUSTOMER |
| 15 | `MediaApiRules` | `GET /api/media/**` | permitAll (endpoint gates private media itself) |
| 16 | `OrderApiRules` | `/api/orders/**` | ROLE_CUSTOMER |
| 18 | `NotificationApiRules` | `/api/notifications/**` | ROLE_CUSTOMER |
| 20 | `AdminApiRules` | `/api/admin/**` | ROLE_ADMIN |
| 30 | `SupplierApiRules` | `/api/supplier/**` | ROLE_SUPPLIER |
| 40 | `CustomerApiRules` | `/api/customer/**` | ROLE_CUSTOMER |
| — | catch-all (`ApiSecurityConfig.java:60`) | anyRequest | authenticated — **satisfiable by a self-minted guest token**; covers `/api/me`, `/api/favorites`, `/api/track` today |

Order-15 three-way tie: harmless (disjoint matchers) but contract-violating — config-authz.md F1. Matchers are disjoint overall, so ordering is currently documentation, not behavior.

## Top 5 priorities

| # | Sev | Finding | Where |
|---|---|---|---|
| 1 | MED | Blanket CSRF exemption on `/api/auth/**`: bodyless `POST /guest` and `/logout` are cross-site invocable (forced logout / guest-cart detach via cookie overwrite); JSON logins are protected only by the accidental JSON-content-type + no-CORS combination | [config-authz.md → F5](config-authz.md#f5-med-blanket-csrf-exemption-on-apiauth-bodyless-endpoints-are-cross-site-invocable-json-endpoints-rely-on-an-implicit-defense) |
| 2 | MED | Nothing outside `/api/**` has any security chain (Boot default backs off): currently only `/error`, but any new non-`/api` endpoint or actuator addition ships with zero protection and no headers | [config-authz.md → F4](config-authz.md#f4-med-everything-outside-api-has-no-security-filter-chain-at-all) |
| 3 | MED | `SecurityMapper.fromJwt` throws NPE on signature-valid tokens missing `supplierId` (or a UUID `sub`) → 500s from every `@Current*` endpoint instead of 401/403 | [token-web.md → A1](token-web.md#a1-med-securitymapperfromjwt-crashes-with-500s-on-signature-valid-tokens-with-unexpected-claim-shapes-known-npe) |
| 4 | MED | Ephemeral JWT key fallback is warn-only: a prod deploy missing key config silently self-invalidates all sessions per restart and breaks multi-instance token validation | [config-authz.md → F6](config-authz.md#f6-med-ephemeral-jwt-key-fallback-is-warn-only--a-misconfigured-production-boots-with-self-invalidating-keys) |
| 5 | MED | No rate limiting/lockout on `/login`, `/register`, `/forgot-password`, `/resend-verification` — credential stuffing and mail-bomb abuse are unbounded | [token-web.md → W10](token-web.md#w10-med-no-rate-limiting-or-lockout-on-the-credential-endpoints) |

Also MED: guest-satisfiable catch-all (config-authz.md F7), cookie-clear-only logout (token-web.md W2), undeclared security→customer dependency (token-web.md W4). No HIGH findings: the module is genuinely well-built — enumeration-resistant where it matters, constant-time secret compare, HttpOnly/Secure/SameSite cookie discipline, typed guest tokens, and the failure modes above are hardening/latent rather than live exploits.

## Cross-cutting items affecting this module

### CC-1 — Authorization is path×role only; permissions are minted but never loaded nor checked **(CANONICAL write-up)**

> **Status 2026-08-17: the permission model is back, and this time it is granted AND checked.** The
> `admin` module owns admins and their `AdminPermission` grants and implements `shared.web.AdminPermissionSource`;
> `JwtTokenService.issue` resolves an admin's codes through `AdminPermissionResolver` and mints them as
> `PERM_<code>` authorities beside `ROLE_ADMIN`; `SessionResponseAssembler` reports them on `/api/me`;
> `AdminApiRules` demands `hasAuthority("PERM_MANAGE_ADMINS")` on `/api/admin/admins/**` — the first real
> permission check. Grants change take effect through `SessionRevocation.endAllSessions` (re-login mints the new
> set). The other `/api/admin/**` slices are still role-only until each module adds its own `hasAuthority` line.
> The paragraphs below describe the 2026-07 state and the 2026-08-03 deletion that preceded this.


The entire authorization decision is the rule table above: URL prefix × `ROLE_*`. The fine-grained permission machinery exists end-to-end in this module's token pipeline and is *dead on both ends*:

- **Minting works:** `SecurityMapper.authorities` emits `PERM_<code>` per granted permission (`internal/authority/SecurityMapper.java:41-57`), `JwtTokenService.issue` writes them into the `authorities` claim (`internal/token/JwtTokenService.java:49-61`), and `fromJwt` reverses them forward-compatibly (`SecurityMapper.java:93-105`) — all unit-tested.
- **…but the input is always empty:** iam authenticates every user with `Set.of()` permissions (`iam/internal/application/AuthenticateUserHandler.java:141`, marked TODO), so real tokens never carry a `PERM_*`.
- **…and nothing ever checks one:** zero `@EnableMethodSecurity` / `@PreAuthorize` / `@Secured` in `src/main/java`; no rule bean uses `hasAuthority("PERM_…")`; `UserRole.hasPermission` (`UserRole.java:22-29`) has **zero callers** in main or test code.

Consequences: every admin is omnipotent regardless of granted `AdminPermission`s; every supplier likewise within `/api/supplier/**`; `SupplierRole.supplierId` scoping and customer-ownership checks exist only where individual use cases hand-rolled them. Direction: (1) iam loads real permissions at authentication; (2) enforce at the use-case edge — either `@EnableMethodSecurity` + `hasAuthority("PERM_…")` on use-case methods, or explicit `UserRole.hasPermission` calls (the seam already exists). The security module's share of the work is done and tested; the gap is upstream (iam) and downstream (call sites). Modules whose endpoints lack ownership checks cite CC-1 with their own evidence.

### CC-2 — Error contract

Local evidence: module-private `ErrorResponse` record (`internal/web/AuthController.java:254`, one of the codebase's duplicates); hand-written JSON in `ApiAuthErrorHandlers.java:48`; no Bean Validation on any auth request record (`AuthController.java:233-252`) — validation is VO-constructor-side, folded by a broad `IllegalArgumentException` handler that also leaks internal exception messages (`AuthController.java:224-227`; finding token-web.md W3).

### CC-5 — Token lifecycle **(CANONICAL write-up)** ✅ Mostly fixed 2026-07-26 (revocation still open)

> **What landed.** One property source for every session lifetime (`AuthTokenProperties`: `app.auth.token-ttl`,
> `session-max`, `guest-cookie-ttl`) — the three hard-coded 1h constants and both "keep them in sync" comments are
> gone (A6). Claim-shape fragility is closed: `fromJwt` rejects a missing/non-UUID `sub` or `supplierId` with
> `BadJwtException`, which the argument resolver reports as **401**, the same as an expired token, instead of the
> NPE-driven 500 it was (A1). And sessions no longer hard-stop mid-flow: `SlidingSessionFilter` re-issues the
> `access_token` cookie once a token is more than half spent.
>
> **The renewal trade-off, stated plainly.** Renewal was chosen over a refresh-token flow because it needs no second
> cookie, no server-side token store and **no frontend change**. The cost is that it re-mints from the token's own
> claims rather than re-reading iam, so (a) a role or permission change lands only when the current token expires,
> and (b) a leaked cookie can be slid forward too — the worst case for a stolen token goes from ≤1h to
> ≤`session-max` (12h). `app.auth.session-max=PT0S` disables renewal and restores the old ceiling. This is also why
> the remaining gap matters more than before, not less:
>
> **Still open — revocation.** `POST /api/auth/logout` clears the cookie and nothing else; any copy of the JWT stays
> valid until `exp`. The `jti` + Caffeine denylist from token-web.md W2 is unbuilt. Sign-out is a client-side
> gesture, not a server-side invalidation — do not assume otherwise.
>
> **Guest tokens: unchanged, and deliberately so.** A guest token still carries no `exp`. Losing it means losing the
> visitor's cart, and it grants nothing but `ROLE_GUEST` (cart + favourites attribution), so its lifetime is bounded
> by the cookie — now `app.auth.guest-cookie-ttl`, 400 days, where browsers clamp anyway, slid forward by each
> `POST /api/auth/guest`. `SlidingSessionFilter` skips guest tokens entirely (there is no `exp` to extend), and
> `readGuestId` still refuses any token without `typ=guest`. **This stays acceptable only while `ROLE_GUEST` grants
> nothing beyond attribution** — if guest privileges ever grow, this decision has to be revisited first.


- **1h TTL hard-coded three times:** `internal/token/JwtTokenService.java:35` (`TTL_SECONDS = 3600` + TODO), `internal/web/AuthController.java:47-48` (`USER_TOKEN_TTL`, "keep them in sync" comment), `internal/config/DevAuthInjectionFilter.java:50-51`. Comment-enforced sync only → finding token-web.md A6 (single `app.auth.token-ttl` property).
- **No refresh:** sessions hard-stop at 60 minutes mid-flow; the SPA's only recovery is re-login.
- **No revocation:** logout clears the cookie and nothing else (`AuthController.java:170-174`); a leaked token stays valid until `exp` → finding token-web.md W2 (interim `jti` denylist; target access+refresh rotation).
- **Guest tokens never expire by design:** no `exp` claim (`JwtTokenService.java:70-82`), lifetime bounded only by the 400-day browser cookie cap (`AuthController.java:49-53`, slid forward on each `POST /api/auth/guest` renewal, `AuthController.java:126-133`) and by signing-key rotation. Acceptable **only while** `ROLE_GUEST` grants nothing beyond cart/favorites attribution — must be revisited if guest privileges ever grow.
- **Claim-shape fragility:** `SecurityMapper.fromJwt` NPEs on a missing `supplierId` claim (`internal/authority/SecurityMapper.java:81`) and on a missing/non-UUID `sub` (`:69`) → finding token-web.md A1. This is the failure mode that makes *any* future claim change risky while 1h tokens are in flight.

### CC-6 — Committed dev secrets & config ownership **(CANONICAL write-up)** ✅ Fixed 2026-07-26 (externalization; rotation still open)

> **What landed:** all three values are gone from `application-dev.properties`. They now resolve from the env-var placeholders already declared in `application.properties` (`${STRIPE_SECRET_KEY:}`, `${STRIPE_WEBHOOK_SECRET:}`, `${FRONTEND_REVALIDATE_SECRET:}`) or from `./config/application-dev.properties` — an untracked file in Spring Boot's external config directory (alongside the existing `./config/jwt/`), which outranks the classpath file. Template: `config/application-dev.properties.example`; `.gitignore` covers `/config/*.properties`. `CommittedSecretsTest` fails the build if a credential is ever assigned in a tracked `src/main/resources` properties file again (comments are exempt, so the docs may keep showing `sk_test_…` shapes).
>
> **Still open (user action, tracked in the execution plan's Blocked list):** the exposed values remain readable in git history up to `0e660e6` and must be **rotated** in the Stripe dashboard and in the frontend's `.env.local`. The last bullet's other half — inverting the default profile so a deployment missing `SPRING_PROFILES_ACTIVE` doesn't boot dev — is *not* done here; it is a behavioural change to prod deployment and belongs with the config-authz.md F9 mitigations.

- `application-dev.properties:33-34`: real Stripe TEST secret key (`sk_test_…`) and webhook signing secret (`whsec_…`) committed.
- `application-dev.properties:28`: the frontend revalidate secret committed — and this one is **an API credential**, not just a webhook token: the same value is the `X-Frontend-Key` that `FrontendKeyAuthenticationFilter` accepts as `ROLE_FRONTEND` for all of `/api/frontend/**` (dual use documented in `application.properties:86-94`).
- **Compounding factor — dev is the default profile:** `application.properties:5` sets `spring.profiles.active=dev`, so a deployment that forgets `SPRING_PROFILES_ACTIVE` runs with these secrets active, `Secure` off on the auth cookie (`application-dev.properties:8`), JWT `generate-if-missing` on (`:14-16`), and the dev-auth-injection *bean* present (one property from full-admin-on-every-request — mitigations reviewed in config-authz.md F9).
- Action: rotate the revalidate secret, move all three values to untracked local config, and invert the default (prod-safe base profile, dev opt-in) or fail startup on dev-profile misuse.

### CC-7 — Test shape

4 test files: `SecurityMapperFromJwtTest` (4), `JwtConfigTest` (3), `JwtTokenServiceTest` (5) — real unit tests, a codebase rarity — plus `ApiSecurityIntegrationTest` (19 tests, `@SpringBootTest` + MockMvc; no `@WebMvcTest`). Chain basics, token-blind regressions, guest lifecycle and anti-enumeration are covered. **Gaps for a security module:** no CSRF-enforcement test (no test POSTs a protected endpoint with/without `X-XSRF-TOKEN`), no per-zone role matrix (cart guest-vs-customer, orders guest→403, frontend-key accept/reject, supplier happy path), no `@Current*` mismatch tests, nothing pinning the "no chain outside /api" posture.

### CC-8 — Stale docs

`security/package-info.java:5-7` claims the module "depends only on the iam module's public API … no cross-module coupling" — contradicted by the direct `customer.CustomerQueries` dependency (`internal/web/SessionResponseAssembler.java:3,21`; finding token-web.md W4). `GuestAuthenticated.java:9-11` and `GuestSignInPublisher.java:11-12` name `booking` as the merge consumer; the actual listeners live in `cart` and `favorites` (finding token-web.md W7). Otherwise the module's Javadoc is unusually accurate and detailed.

_CC-3 (pagination), CC-4 (schema) and CC-9 (dead/unwired) do not manifest: the module is stateless, has no list endpoints, and everything it wires is used (the one dead method, `UserRole.hasPermission`, is CC-1's missing seam, kept deliberately)._

## Notes for the root summary

- `app.assets.cache-max-age-days` (`application.properties:38`) has no consumer in `src/main/java` — dead config.
- The SPA reaches the API through the Next.js proxy (same-site), which is why SameSite=Lax + no CORS works at all; any move to direct browser→API calls must revisit CSRF/CORS as a unit (see config-authz.md F5).
