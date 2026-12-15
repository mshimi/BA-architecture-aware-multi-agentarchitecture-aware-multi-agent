# iam — Module Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 42 main files + 17 test files reviewed · docs-only review, no code changed_
_Scope: `com.example.demo.iam.**` (module root API, `internal/application`, `internal/domain`, `internal/infrastructure`). The module has no queries or web layer — the auth HTTP edge lives in the `security` module and is out of this review's scope._

## Purpose

`iam` owns identity and account lifecycle: the `User` aggregate (customers, suppliers-staff and admins are all one aggregate distinguished by `Role`), email/password and OAuth (Google/Apple/Facebook) authentication, email-verification and password-reset token issuance with throttling, account state management (deactivate/suspend/delete with an explicit `UserState` machine), and role promotion. Its callers are the `security` module (`AuthController` folds the use-case `Result`s into JWT cookies) and admin flows; it publishes `IamEvent`s consumed by `customer` (profile seeding), `notification` (verification/reset mail — the raw token travels only in the event) and its own listeners. It consumes `supplier.SupplierQueries` for promotion eligibility.

## Current-state map

```
iam/
├── (root API, 12)          AuthenticateUser/VerifyEmail/PasswordManager/UserStateManagement/
│                           ChangeUserRole use-case interfaces (sealed Commands), AuthenticatedUser,
│                           Role, AppPermission + Admin/SupplierPermission enums, sealed IamEvent,
│                           sealed IamException — style: root-interface + internal Handler
├── internal/application/   5 @UseCase handlers, 2 @ApplicationModuleListener components
│                           (EmailVerificationTokenIssuer, UserRoleChangedListener — the latter a TODO
│                           stub), OAuthIdentityClient port. No queries layer, no web layer.
├── internal/domain/
│   ├── user/               User aggregate (AbstractAggregateRoot, registerEvent), Credential/Email/
│   │                       UserName embeddables, UserState state machine, plain UserRepository port
│   └── token/              Token aggregate (hash-only, single-use), TokenType (24h/1h TTLs),
│                           UserTokens non-persistent throttle holder (60s cooldown, cap 3), 2 ports
└── internal/infrastructure/ package-private JPA repos + adapters, IamInfraConfig (PasswordEncoder,
                            Clock), OAuthClientProperties, RestClientOAuthIdentityClient
```

No jOOQ, no caching, no `@RestControllerAdvice` (no web layer). Conventions are otherwise followed closely: ports in domain, package-private handlers/adapters, events registered on the aggregate, heavy and mostly accurate Javadoc.

## Top 5 priorities

| # | Sev | Finding | Where |
|---|-----|---------|-------|
| 1 | HIGH | [A1](application.md#a1-high-registration-returns-a-session-grade-result-for-an-account-that-is-not-allowed-to-sign-in) Registration returns a session-grade `AuthenticatedUser` for a `PENDING_VERIFICATION` account — the security edge mints a 1h JWT from it, so the email-ownership gate only guards later logins | `internal/application/AuthenticateUserHandler.java:61` |
| 2 | HIGH | [D1](domain.md#d1-high-named-state-transitions-dont-pin-their-source-state--an-email-verification-link-can-lift-a-suspension) Named `UserState` transitions don't pin their source state — a live verification link moves `SUSPENDED`/`DEACTIVATED` accounts to `ACTIVE`, undoing an admin suspension | `internal/domain/user/UserState.java:107-110` |
| 3 | HIGH | [A2](application.md#a2-high-a-second-verification-link-blows-up-with-a-500) Second verification link → unhandled `IllegalStateException` → 500 (up to 3 live tokens per user, each 24h) | `internal/application/VerifyEmailHandler.java:69` |
| 4 | MED | [I7](infrastructure.md#i7-med-oauth-identity-accepted-without-email_verified-or-id_token-verification) OAuth identity trusted without `email_verified`; Apple id_token decoded with no signature/iss/aud check | `internal/infrastructure/RestClientOAuthIdentityClient.java:55-100` |
| 5 | MED | [I6](infrastructure.md#i6-med-bare-new-bcryptpasswordencoder--no-algorithm-agility-fixed-strength-10) Bare `BCryptPasswordEncoder` (strength 10, no `DelegatingPasswordEncoder`) — no hash-upgrade path | `internal/infrastructure/IamInfraConfig.java:22` |

Close runners-up: [A12](application.md#a12-med-login-timing-oracle-undoes-the-anti-enumeration-work) login timing oracle, [A4](application.md#a4-med-a-successful-password-reset-leaves-sibling-reset-tokens-valid) reset tokens surviving a successful reset, [I1](infrastructure.md#i1-med-no-uniqueness-on-signup_source-provider_user_id--an-oauth-race-can-permanently-break-an-identity) missing provider-subject uniqueness.

Finding counts: **domain** 7 (1 HIGH / 1 MED / 5 LOW) · **application** 14 (2 HIGH / 7 MED / 5 LOW) · **infrastructure** 8 (0 HIGH / 5 MED / 3 LOW).

## Cross-cutting items affecting this module

- **CC-1 Authorization** — canonical evidence lives here: `internal/application/AuthenticateUserHandler.java:141` builds every `AuthenticatedUser` with `Set.of()` and a TODO — `PERM_*` permissions are never loaded for ADMIN/SUPPLIER, so the `AdminPermission`/`SupplierPermission` enums and `AppPermission.code()` are minted-but-unchecked machinery. Related known TODOs in the same handler: `:100` (OAuth email conflict — no account-linking flow) and `:128` (`PENDING_VERIFICATION` folded into generic `AccountInactive`). Additionally, no iam use case carries caller identity — `UserStateManagementUseCase.Delete(userId)` and `PasswordManagerUseCase.Change(userId, …)` trust whatever id the web layer passes; ownership is enforced only outside this module.
- **CC-4 Schema management** — `users`/`tokens` constraints (email unique, token_hash unique, enum checks) exist only via `ddl-auto`/hand-maintained `db/create.sql:62,68`; the missing partial unique index on `(signup_source, provider_user_id)` (finding [I1](infrastructure.md#i1-med-no-uniqueness-on-signup_source-provider_user_id--an-oauth-race-can-permanently-break-an-identity)) must be added to `create.sql` by hand per the established workflow.
- **CC-5 Token lifecycle** — local manifestation: a password reset/change (`internal/application/PasswordManagerHandler.java:93,106`) revokes nothing — previously issued 1h JWTs keep working after the user resets a compromised password (no revocation exists platform-wide), compounding [A4](application.md#a4-med-a-successful-password-reset-leaves-sibling-reset-tokens-valid).
- **CC-7 Test shape** — iam is genuinely one of the best-tested modules: 17 test files, real unit tests (state machine, token policy, handlers with real `BCryptPasswordEncoder`) plus standalone `@ApplicationModuleTest` integration tests with `Scenario`/`AssertablePublishedEvents`. Gaps: `internal/application/VerifyEmailHandlerTest.java:30` is an empty `//TODO` stub with dead imports, and `RestClientOAuthIdentityClient` has no test at all (the port is always mocked).
- **CC-8 Stale docs** — iam has **no module-level `package-info.java`** (verified absent), and `internal/domain/user/package-info.java:5-9` describes `TwoFactorAuth`, `TravelPreferences`, `NotificationPreferences` and "audit timestamps" that do not exist on the aggregate, plus "activation / verification flags" that were replaced by the `UserState` machine it doesn't mention.
- **CC-9 Dead/unwired** — `internal/application/UserRoleChangedListener.java:16-17` is a TODO stub: promoting a user to SUPPLIER provisions no supplier profile and grants no default permissions; the event is consumed into a no-op.

## Notes for the root summary

- `security/internal/web/AuthController.java:195` mints a full user JWT on register — the consumer half of iam finding A1; fixing A1 requires a coordinated change there (201 without session cookie for pending accounts).
- `shared/inputs/UserPassword.java:15-25`: policy is min-8 + one uppercase only, with **no maximum length** (bcrypt ignores bytes beyond 72) — shared module's scope, flagged from iam's password paths.
- No per-IP rate limiting exists in front of `/api/auth/**` (login, resend-verification, forgot-password); iam's per-account token throttle is the only brake. Complementary web-tier limiting belongs to the security module.
- `security`'s `AuthController` hard-codes `USER_TOKEN_TTL = 1h` mirroring `JwtTokenService` (CC-5 duplication, security scope).
