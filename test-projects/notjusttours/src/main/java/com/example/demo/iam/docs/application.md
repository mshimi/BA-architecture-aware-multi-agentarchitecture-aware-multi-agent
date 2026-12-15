# iam — Application Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 20 files reviewed (8 in `internal/application`, 12 module-root API) · docs-only review, no code changed_
_Scope: `iam/internal/application/**` (AuthenticateUserHandler, VerifyEmailHandler, PasswordManagerHandler, UserStateManagementHandler, ChangeUserRoleHandler, EmailVerificationTokenIssuer, UserRoleChangedListener, OAuthIdentityClient port) plus the module-root use-case API (use-case interfaces, AuthenticatedUser, Role, AppPermission/AdminPermission/SupplierPermission, IamEvent, IamException)_

## What's already good

- Every use case is a sealed `Command` hierarchy folded by an exhaustive `switch` — no `instanceof` chains, and adding a variant is a compile error until every handler copes. The same sealed trick on `IamException` lets the consuming controller map failures exhaustively.
- Enumeration resistance is deliberate and documented at the exact decision points: resend and forgot-password always return success with an explanatory comment (`VerifyEmailHandler.java:88-90`, `PasswordManagerHandler.java:77-79`), `InvalidCredentials` is generic on purpose (`AuthenticateUserHandler.java:124`), and the password is verified **before** account state is revealed (`AuthenticateUserHandler.java:118-131`) — so `AccountInactive` never leaks to someone who doesn't know the password.
- `ChangeUserRoleHandler` fails closed on supplier eligibility: `Boolean.TRUE.equals(...)` treats "cannot confirm" (`null`) as a rejection (`ChangeUserRoleHandler.java:59-63`), and the test suite pins that branch.
- A `Clock` is injected wherever time drives policy (token throttling, expiry), keeping handlers unit-testable — and the raw token travels only inside the imperatively published `IamEvent`s, never persisted.

## Findings

### Logic & correctness

#### A1 [HIGH] Registration returns a session-grade result for an account that is not allowed to sign in ✅ Fixed 2026-07-26
- **Where:** `iam/internal/application/AuthenticateUserHandler.java:61`; consumed at `security/internal/web/AuthController.java:195`
- **Problem:** `registerWithEmail` returns `Result.success(authenticated(user, true))` while the freshly created account is `PENDING_VERIFICATION`. `AuthenticatedUser` is documented as the value channels build sessions/JWTs from, and the security module does exactly that: `POST /api/auth/register` mints a 1h user JWT cookie on this success. So the email-ownership gate only guards *subsequent logins* — anyone can register with an address they don't own and immediately hold an authenticated CUSTOMER session (place orders with the victim's email as identity), while paradoxically a login with the same credentials one second later is refused with `AccountInactive`.
- **Fix:** Don't hand session material to unverifiable accounts: either return a distinct registration result that carries no `AuthenticatedUser` until the account is `ACTIVE`, or add the account's sign-in eligibility to `AuthenticatedUser` (e.g. `canAuthenticate`) and make the contract explicit that channels must not mint tokens when it's false. Coordinate with `AuthController` (its 201-with-cookie branch must become 201-without-cookie for pending accounts).
- **Effort:** M

#### A2 [HIGH] A second verification link blows up with a 500 ✅ Fixed 2026-07-26
- **Where:** `iam/internal/application/VerifyEmailHandler.java:69`
- **Problem:** `confirm` calls `user.verifyEmail()` unconditionally after consuming the token. A user can hold up to 3 live verification tokens (resends), each valid 24h and each individually consumable — consuming token B after token A already activated the account makes `verifyEmail()` throw `IllegalStateException` (`ACTIVE → ACTIVE` is not a legal transition), which escapes the `Result` channel as an unhandled 500. The same unguarded call is what lets a verification link un-suspend an account (domain-side fix in [D1](domain.md#d1-high-named-state-transitions-dont-pin-their-source-state--an-email-verification-link-can-lift-a-suspension)).
- **Fix:** Guard in the handler: if the user is no longer `isPendingVerification()`, return success (idempotent confirm) or `InvalidToken` — and on successful confirmation revoke the user's remaining live `EMAIL_VERIFICATION` tokens so the window closes entirely.
- **Effort:** S

#### A3 [MED] Duplicate-registration race surfaces as a 500 instead of `EmailAlreadyRegistered`
- **Where:** `iam/internal/application/AuthenticateUserHandler.java:53-60` (email), `:98-105` (OAuth)
- **Problem:** Both registration paths are check-then-act: `existsByEmail` followed by `save`. Two concurrent registrations for the same address both pass the check; the loser hits the `users.email` unique index and the raw `DataIntegrityViolationException` propagates as a 500 — the typed `EmailAlreadyRegistered` (→ 409) is only produced by the happy-path check.
- **Fix:** Keep the fast-path check, but catch `DataIntegrityViolationException` around `users.save(...)` and map it to `Result.failure(new EmailAlreadyRegistered(email))`.
- **Effort:** S

#### A4 [MED] A successful password reset leaves sibling reset tokens valid
- **Where:** `iam/internal/application/PasswordManagerHandler.java:85-89` (`confirm` consumes only the presented token), `:100-111` (`change` touches none)
- **Problem:** A user may hold up to 3 live `PASSWORD_RESET` tokens. `Confirm` consumes only the one presented; the others stay valid for the rest of their 1h TTL, and a signed-in `Change` invalidates nothing. The canonical threat this feature defends against — attacker briefly had inbox access and harvested a reset link — survives the very action ("reset my password") a victim takes to secure the account.
- **Fix:** On successful `Confirm` **and** `Change`, load the user's live `PASSWORD_RESET` tokens (`UserTokensRepository.load`) and consume/delete them all (add a small `revokeAll(now)` to `UserTokens` and persist). Same idea applies to leftover verification tokens (see A2).
- **Effort:** M

#### A5 [MED] Token-issuance throttle is check-then-act — concurrency bypasses cooldown and cap
- **Where:** `iam/internal/application/VerifyEmailHandler.java:81-86`, `iam/internal/application/PasswordManagerHandler.java:70-75`, `iam/internal/domain/token/UserTokens.java:93-99`
- **Problem:** The 60s cooldown / 3-live-token cap is evaluated on an in-memory snapshot (`load` → `canIssue` → `saveAll`) with no locking or database guard. N parallel resend/forgot requests for the same address each see the same snapshot and all pass, so the throttle — the module's only defence against verification/reset mail flooding — is best-effort only.
- **Fix:** Serialise per (user, type): make the active-token query a `PESSIMISTIC_WRITE` lock inside the existing transaction, or take a Postgres advisory lock keyed on `hash(userId, type)` before evaluating the policy.
- **Effort:** M

#### A6 [MED] Illegal state/role transitions escape the `Result` channel as 500s
- **Where:** `iam/internal/application/UserStateManagementHandler.java:14-15` (Javadoc embraces it), `:35-41`; `iam/internal/application/ChangeUserRoleHandler.java:45-53` (`ChangeUserRoleHandlerTest.java:110-111` pins the throw)
- **Problem:** The aggregates throw `IllegalStateException` on an illegal transition (deactivate an already-deactivated user, promote a non-customer), and the handlers let it fly. These are *expected* admin flows — a double-clicked admin action or a stale admin screen produces a 500 instead of a typed failure, contradicting the module's own design goal that "callers fold the outcome instead of catching exceptions for expected flows" (`AuthenticateUserUseCase.java:16-19`).
- **Fix:** Add an `IamException.InvalidStateTransition` (or `IllegalTransition`) variant; in both handlers catch `IllegalStateException` around the mutation and map it. Aggregates stay strict.
- **Effort:** M

#### A7 [LOW] OAuth exchange failures are swallowed without a trace
- **Where:** `iam/internal/application/AuthenticateUserHandler.java:78-82`
- **Problem:** `catch (RuntimeException ex)` discards the exception entirely — the class has no logger (module style is explicit `LoggerFactory` loggers). A misconfigured client secret or a provider outage manifests only as anonymous `IDENTITY_PROVIDER_ERROR` 502s with nothing in the logs to diagnose; the broad catch also silently masks genuine bugs (NPEs) in the adapter.
- **Fix:** Add a logger; log warn with provider and exception before returning the failure.
- **Effort:** S

#### A8 [LOW] Malformed provider email escapes the OAuth failure envelope
- **Where:** `iam/internal/application/AuthenticateUserHandler.java:97`
- **Problem:** `new shared.inputs.Email(identity.email())` throws `IllegalArgumentException` for a malformed address, bypassing the try/catch at `:78-81` (which only wraps the exchange). The client then sees `INVALID_INPUT`/400 blaming *their* input for the provider's bad payload, instead of `IdentityProviderError`.
- **Fix:** Include identity normalisation (email VO + `displayName` derivation) inside the same guarded block that maps to `IdentityProviderError`.
- **Effort:** S

### Organization

#### A9 [MED] Application layer imports a foreign module's API directly instead of going through a gateway
- **Where:** `iam/internal/application/ChangeUserRoleHandler.java:9` (`import com.example.demo.supplier.SupplierQueries`), `:29`
- **Problem:** The codebase convention routes synchronous cross-module calls through anti-corruption `Gateway` classes under `internal/external` — the only place foreign module types may be imported. `ChangeUserRoleHandler` binds `supplier`'s public API (via `ObjectProvider`) straight into the use-case layer; iam currently has no `internal/external` package at all.
- **Fix:** Introduce `iam/internal/external/SupplierGateway` exposing `boolean isActiveSupplier(UUID)` (fail-closed inside), inject that. The `ObjectProvider` + `Boolean.TRUE.equals` logic moves with it.
- **Effort:** S

### Readability

#### A10 [LOW] Broken Javadoc link `{@link UserTokens#}`
- **Where:** `iam/internal/application/VerifyEmailHandler.java:28`
- **Problem:** The member reference after `#` is empty — the doc build renders it broken; the sibling `PasswordManagerHandler.java:32` shows the intended form (`UserTokens#issue(Instant)`).
- **Fix:** Complete the reference.
- **Effort:** S

#### A11 [LOW] `EmailVerificationTokenIssuer` discards the delegated `Result`
- **Where:** `iam/internal/application/EmailVerificationTokenIssuer.java:29`
- **Problem:** The listener drops the `Result` of `verifyEmail.execute(new Resend(...))`. Today `Resend` can't fail, but if it ever returns a failure (or the throttle silently declines on an event redelivery) there is zero trace that a newly registered user got no verification mail.
- **Fix:** Capture the result and log (the class has no logger either); a failure here is worth a warn.
- **Effort:** S

### Security

#### A12 [MED] Login timing oracle undoes the anti-enumeration work
- **Where:** `iam/internal/application/AuthenticateUserHandler.java:64-68`, `:120-122`
- **Problem:** For an unknown email the handler returns `InvalidCredentials` without ever calling `passwordEncoder.matches` (and the short-circuit `&&` at `:120-122` does the same for OAuth-only accounts), while a real email account costs a full bcrypt verify (~50-100ms at strength 10). Response-time measurement therefore distinguishes "account exists" from "doesn't" despite the deliberately generic error — the same signal the silent no-ops elsewhere work hard to hide.
- **Fix:** Pre-encode a static dummy hash once; on the unknown-email and no-password paths run `passwordEncoder.matches(rawPassword, DUMMY_HASH)` before returning the failure.
- **Effort:** S

#### A13 [MED] No failed-login throttling or lockout anywhere in the module
- **Where:** `iam/internal/application/AuthenticateUserHandler.java:64-68` (nothing counts failures)
- **Problem:** Token *issuance* is carefully throttled, but password guessing is not: unlimited bcrypt attempts per account, no failed-attempt tracking, no backoff — and no compensating per-IP rate limit exists at the web layer either. Online brute force against a known email is limited only by bcrypt cost.
- **Fix:** Track consecutive failures per account (in-memory/Caffeine keyed by userId is enough to start) with exponential backoff or temporary lock; emit an event for observability. A web-tier per-IP limiter is complementary, not a substitute (noted for the root summary).
- **Effort:** M

#### A14 [LOW] Password reset ignores account state
- **Where:** `iam/internal/application/PasswordManagerHandler.java:68` (`request` filters only `source == EMAIL`), `:91-96` (`confirm` applies to any state)
- **Problem:** `SUSPENDED`, `DEACTIVATED` and `PENDING_VERIFICATION` accounts can request and complete password resets. No direct sign-in is gained (`canAuthenticate` still gates login), but the platform sends reset mail on behalf of admin-suspended accounts, and any future relaxation of state transitions (see D1) widens this edge.
- **Fix:** In `request`, additionally filter to states where a reset is meaningful (`ACTIVE`, arguably `PENDING_VERIFICATION`); in `confirm`, reject when the account is suspended/deleted.
- **Effort:** S
