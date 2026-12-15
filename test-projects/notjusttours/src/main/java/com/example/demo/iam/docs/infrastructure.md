# iam — Infrastructure Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 8 files reviewed · docs-only review, no code changed_
_Scope: `iam/internal/infrastructure/**` (UserJpaRepository, UserRepositoryAdapter, TokenJpaRepository, TokenRepositoryAdapter, UserTokensRepositoryAdapter, OAuthClientProperties, IamInfraConfig, RestClientOAuthIdentityClient)_

## What's already good

- `TokenRepositoryAdapter.findByRawToken` hashes the presented secret **before** it touches Spring Data (`TokenRepositoryAdapter.java:28-30`), so the raw token never appears in SQL, bind-parameter logs, or query caches — paired with the unique `token_hash` column this is the right shape.
- The JPA repositories are package-private behind plain domain ports, exactly per convention, and the derived property-path queries (`findByEmail_Value`, `findByCredential_SourceAndCredential_ProviderUserId`) keep the embeddables opaque to callers.
- `OAuthClientProperties` is an immutable record (`Map.copyOf` in the compact constructor) and all secrets are bound from env placeholders (`application.properties:69-84`) — nothing committed, unlike the CC-6 offenders elsewhere.
- Owning `PasswordEncoder` and `Clock` beans inside `IamInfraConfig` is what lets every `@ApplicationModuleTest` in this module bootstrap standalone.

## Findings

### Logic & correctness

#### I1 [MED] No uniqueness on (signup_source, provider_user_id) — an OAuth race can permanently break an identity
- **Where:** `iam/internal/infrastructure/UserJpaRepository.java:22`; schema `src/main/resources/db/create.sql:68` (users table: only `email` is unique)
- **Problem:** The OAuth find-or-create in `AuthenticateUserHandler` is unguarded by any constraint on the provider subject. Two concurrent *first* sign-ins with the same Google/Apple/Facebook account can both miss `findByProviderUserId` and insert two rows for one `sub` (with distinct emails this even dodges the email unique index — e.g. Apple's private-relay vs. real email variants; or same email racing past `existsByEmail`). From then on, `findByCredential_SourceAndCredential_ProviderUserId` returns two rows into an `Optional` and Spring Data throws `IncorrectResultSizeDataAccessException` on **every** subsequent sign-in for that identity — a permanent 502 for that user.
- **Fix:** Add a partial unique index `create unique index on users (signup_source, provider_user_id) where provider_user_id is not null` (hand-edit `db/create.sql` per the CC-4 workflow — don't re-run `SchemaExportTest`), and map the violation to the existing conflict failure in the handler.
- **Effort:** M

### Organization

#### I2 [LOW] `UserTokensRepositoryAdapter` is the odd one out
- **Where:** `iam/internal/infrastructure/UserTokensRepositoryAdapter.java:12`
- **Problem:** It is the only `public` adapter in the module (the others are package-private), the only one without Javadoc, and carries stray blank lines / split import blocks (`:8-9`, `:20`) — it visibly predates the polish applied to its siblings.
- **Fix:** Make it package-private, add the one-line adapter Javadoc, tidy imports.
- **Effort:** S

#### I3 [LOW] Dead query method `findByTokenHash`
- **Where:** `iam/internal/infrastructure/TokenJpaRepository.java:18`
- **Problem:** Never called — production goes through `findByTokenHashAndType` only (deliberately, so a reset token can't verify an email). Keeping an un-scoped variant around invites exactly the misuse the scoped one prevents.
- **Fix:** Delete it.
- **Effort:** S

### Performance

#### I4 [MED] `RestClient.create()` with no timeouts — a hung provider pins login threads
- **Where:** `iam/internal/infrastructure/RestClientOAuthIdentityClient.java:43`
- **Problem:** The default `RestClient` has no connect/read timeouts. A stalling provider token endpoint blocks the calling request thread (inside the `@Transactional` authenticate use case, holding a DB connection) indefinitely; a provider brown-out can exhaust the connection pool and take unrelated traffic down with it.
- **Fix:** Build with explicit settings, e.g. `RestClient.builder().requestFactory(ClientHttpRequestFactoryBuilder.detect().build(ClientHttpRequestFactorySettings.defaults().withConnectTimeout(Duration.ofSeconds(3)).withReadTimeout(Duration.ofSeconds(5))))`. Also worth noting: the token exchange currently runs *inside* the authenticate transaction — doing the HTTP round-trip before opening the tx would shrink connection hold time.
- **Effort:** S

#### I5 [LOW] `tokens` rows are never purged and the throttle query is unindexed
- **Where:** `iam/internal/infrastructure/TokenJpaRepository.java:23`; schema `src/main/resources/db/create.sql:62` (only `token_hash` unique, no index on `user_id`)
- **Problem:** Consumed and expired tokens accumulate forever (nothing deletes them), and `findByUserIdAndTypeAndConsumedAtIsNullAndExpiresAtAfter` has no supporting index, so every resend/forgot request scans by `user_id`. Growth is slow (≤3 per user per day per type) but unbounded.
- **Fix:** Scheduled cleanup (`delete from tokens where expires_at < now() - interval '7 days'`) plus an index on `(user_id, type)` in `db/create.sql`.
- **Effort:** S

### Security

#### I6 [MED] Bare `new BCryptPasswordEncoder()` — no algorithm agility, fixed strength 10
- **Where:** `iam/internal/infrastructure/IamInfraConfig.java:22`
- **Problem:** Hashes are stored as raw `$2a$10$…` with no `{id}` prefix. There is no `DelegatingPasswordEncoder`, so the day the work factor must rise (or the algorithm change to argon2/scrypt) every stored hash is ambiguous and migration needs custom code. Strength 10 is today's floor, not a comfortable margin. Adjacent evidence (owned by `shared`, noted for its reviewer): the password policy itself is thin — `shared/inputs/UserPassword.java:15-25` requires only length ≥ 8 + one uppercase and sets **no maximum**, while bcrypt silently ignores everything beyond 72 bytes.
- **Fix:** `PasswordEncoderFactories.createDelegatingPasswordEncoder()` for new hashes, with `setDefaultPasswordEncoderForMatches(new BCryptPasswordEncoder())` so existing prefix-less hashes keep matching; optionally re-encode on successful login via `upgradeEncoding`.
- **Effort:** S

#### I7 [MED] OAuth identity accepted without `email_verified` or id_token verification
- **Where:** `iam/internal/infrastructure/RestClientOAuthIdentityClient.java:55-62` (userinfo path), `:89-100` (`decodeIdTokenClaims`), Javadoc claim `:24-26`
- **Problem:** Two gaps. (1) Neither path reads `email_verified`: Google's userinfo/OIDC payload explicitly carries it and the spec says the email claim must not be trusted otherwise — yet `AuthenticateUserHandler` registers the account straight to `ACTIVE` on the premise that "the provider vouches for the email" (`User.java:87`). An unverified Google-account email lets an attacker pre-register `ACTIVE` accounts under addresses they don't own. (2) The Apple `id_token` is base64-decoded with no signature/`iss`/`aud`/`exp` check. The TLS + client-secret-bound code exchange makes forgery hard in the current flow, but the trust argument is implicit and one refactor away from breaking (e.g. accepting an id_token from the client instead of the token endpoint).
- **Fix:** Require `email_verified == true` when the provider supplies the claim (fail with the existing "no usable identity" path otherwise); validate the id_token against the provider JWKS with `iss`/`aud`/`exp` (Spring Security's `JwtDecoders`/OIDC support does this off the shelf).
- **Effort:** M

#### I8 [MED] Apple client secret is a static config value that will expire in production
- **Where:** `iam/internal/infrastructure/RestClientOAuthIdentityClient.java:32-33` (acknowledged TODO), `iam/internal/infrastructure/OAuthClientProperties.java:32`
- **Problem:** Apple's "client secret" is itself an ES256 JWT with a maximum 6-month lifetime. Supplying it pre-generated via `APPLE_OAUTH_CLIENT_SECRET` means Apple sign-in silently breaks on a calendar schedule and every rotation is a manual redeploy. (Known TODO — recorded here so it doesn't rot.)
- **Fix:** Wire the `.p8` signing key into config and mint the client-secret JWT at call time (cache ~1h) inside this adapter.
- **Effort:** M

## Minor items (uncurated)

- The `Clock` bean (`IamInfraConfig.java:26`) has a generic type and name in the global bean namespace; a second module defining its own `Clock` will collide. Fine today (it's the only one) — consider naming it or moving it to a shared config when a second consumer appears.
- `UserTokensRepositoryAdapter.save` re-saves *all* members (`saveAll(userTokens.members())`, `:29`) including unchanged, already-managed rows — harmless at ≤3 tokens, just noise.
- `OAuthClientProperties.Registration` performs no completeness validation; a half-configured provider fails only at exchange time with an unhelpful downstream error. `@Validated` + `@NotBlank` on the required fields would fail fast at startup.
