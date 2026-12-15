# iam — Domain Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 14 files reviewed · docs-only review, no code changed_
_Scope: `iam/internal/domain/user/**` (User, Credential, Email, UserName, UserState, SignupSource, SignupInitiator, UserRepository, package-info) and `iam/internal/domain/token/**` (Token, TokenType, UserTokens, TokenRepository, UserTokensRepository)_

## What's already good

- `UserState` is a genuinely explicit state machine: the transition table in the Javadoc matches `canTransitionTo` exactly, `transitionTo` centralises legality, and the whole enum is clock- and framework-free. Collapsing the Go model's three flags (`EmailVerified`/`IsActive`/`DeletedAt`) into one value was the right call.
- `Token` is textbook credential hygiene: 256-bit `SecureRandom` secret (`Token.java:36`), only the SHA-256 hash persisted under a unique column (`Token.java:50`), constant-time comparison via `MessageDigest.isEqual` (`Token.java:85`), and single-use + expiry enforced in one place (`consume`).
- The embeddable `Email`/`UserName` VOs re-validate through the shared boundary VOs in their compact constructors, so a reconstituted aggregate can never hold junk — and `Email.tombstonedFor` frees a deleted account's address with a length-guarded fallback (`Email.java:39-44`).
- `UserTokens` is a nice clock-free policy object: every time-dependent decision takes `now` (plus explicit `ttl`/`cooldown`/`max` overloads), which is why `UserTokensTest` can pin every branch without a clock fixture.

## Findings

### Logic & correctness

#### D1 [HIGH] Named state transitions don't pin their source state — an email-verification link can lift a suspension ✅ Fixed 2026-07-26
- **Where:** `iam/internal/domain/user/UserState.java:107-110` (`verifyEmail`), `:117-120` (`reactivate`), `:127-130` (`reinstate`); consumed at `iam/internal/domain/user/User.java:113-116`
- **Problem:** Each named transition is implemented as `transitionTo(TARGET)`, which only checks that the *edge* is legal — not that the *documented source state* holds. `canTransitionTo` allows `SUSPENDED → ACTIVE` (the reinstate edge, `UserState.java:89`) and `DEACTIVATED → ACTIVE` (the reactivate edge, `:88`). Consequences: (a) an admin suspends a still-pending account; the user clicks their still-live verification link (24h TTL, up to 3 live tokens) and `verifyEmail()` silently moves `SUSPENDED → ACTIVE`, undoing the suspension; (b) a verified-then-deactivated account is likewise re-activated by a leftover verification link; (c) an admin `Reactivate` command works on a `SUSPENDED` account and `Reinstate` works on a `DEACTIVATED` one, blurring two operations the module deliberately keeps distinct.
- **Fix:** Make each named transition assert its documented source before delegating, e.g. in `verifyEmail()`: `if (this != PENDING_VERIFICATION) throw new IllegalStateException(...)` (same pattern for `reactivate`/`reinstate` requiring `DEACTIVATED`/`SUSPENDED`). Keep `canTransitionTo` as the shared legality map. Pair with the handler-side guard in [A2](application.md#a2-high-a-second-verification-link-blows-up-with-a-500) so the confirm flow degrades gracefully instead of throwing.
- **Effort:** S

#### D2 [LOW] `Credential` factories don't enforce the "two valid shapes" the Javadoc promises
- **Where:** `iam/internal/domain/user/Credential.java:40-44`
- **Problem:** The compact constructor only checks `source != null`. `Credential.emailPassword(null)` and `Credential.oauth(GOOGLE, null, …)` both construct silently, although the class Javadoc claims the factories "construct the two valid shapes". A null `passwordHash` on an EMAIL credential is only caught much later as a failed login (`AuthenticateUserHandler` treats it as a wrong password).
- **Fix:** In the compact constructor (or the factories): EMAIL requires non-blank `passwordHash`; OAuth sources require non-blank `providerUserId`.
- **Effort:** S

#### D3 [LOW] `UserTokens.activeToken()` is order-dependent and production-unused
- **Where:** `iam/internal/domain/token/UserTokens.java:56-58`
- **Problem:** `activeTokens.stream().findFirst()` returns "a live token" in whatever order the JPA query happened to return rows — no ordering is defined anywhere. The method is only called from `UserTokensTest`; no production code uses it.
- **Fix:** Delete it (the test can assert via `activeCount()`/`members()`), or define it as "most recently issued" with an explicit `max(comparing(Token::createdAt))`.
- **Effort:** S

### Readability

#### D4 [LOW] Typo'd TODO floating inside `Credential`'s component list — and it points at a known Hibernate trap
- **Where:** `iam/internal/domain/user/Credential.java:26`
- **Problem:** `//TODO make it embadded and save it as JSNB if possible later.` sits between two record components ("embadded", "JSNB"). Beyond the typos: this project has already established that JSON-persisted VOs must **not** be `@Embeddable` (the Hibernate structured-JSON path bypasses the Jackson FormatMapper) — so the TODO, taken literally, would reintroduce a bug class the codebase already fought.
- **Fix:** Rewrite as an accurate note ("consider persisting the OAuth payload trio as a `@JdbcTypeCode(JSON)` value in its own non-embeddable VO") or delete it.
- **Effort:** S

#### D5 [LOW] `Token`'s package-private accessors are mis-indented
- **Where:** `iam/internal/domain/token/Token.java:97-109`
- **Problem:** `type()`, `createdAt()`, `expiresAt()` and `isConsumed()` all carry a stray leading space (` TokenType type() {`), visually off-grid from the rest of the file.
- **Fix:** Re-indent.
- **Effort:** S

#### D6 [LOW] `User.isPendingVerification()` Javadoc says the opposite of what it returns
- **Where:** `iam/internal/domain/user/User.java:215`
- **Problem:** "Whether this account is Verified" documents a method that returns `true` when the account is *not* yet verified.
- **Fix:** "Whether this account still awaits email confirmation."
- **Effort:** S

### Security

#### D7 [MED] Self-service delete keeps all personal data forever
- **Where:** `iam/internal/domain/user/User.java:183-187`
- **Problem:** `delete()` — documented as "the user erases their own account" — only tombstones the email. The tombstone itself embeds the original address in plaintext (`deleted-<id>-ada@example.com`, `Email.java:40`), and first/last name, bcrypt hash, `provider_email`, `provider_name` and `provider_user_id` all stay in the row indefinitely. There is no purge job. For a user-invoked erasure this is a data-retention/GDPR-erasure problem, not just hygiene.
- **Fix:** On `delete()`, additionally null the name and credential payload (keep `signup_source` for stats), and/or hash the original address into the tombstone instead of embedding it; alternatively schedule a hard-purge of `DELETED` rows after a retention window.
- **Effort:** M

## Minor items (uncurated)

- `Credential`'s class Javadoc (`Credential.java:10-11`) and `User.registerWithOAuth`'s Javadoc say "Google / Apple" — Facebook is equally supported (`SignupSource.FACEBOOK`).
- `Token`'s `user_id`, `created_at`, `expires_at` columns lack `nullable = false` while `token_hash` has it (`Token.java:44-55`); under `ddl-auto` the invariants exist only in code.
- `IamEvent` convenience constructors stamp `Instant.now()` at construction — for `registerEvent`-published events this is registration time, fine; just don't reuse them for replay/backfill.
- `UserTokens`'s Javadoc name-drops `CurrencyCatalog` from another module (`UserTokens.java:10`) — a cross-module doc coupling that will go stale silently.
- `user/package-info.java` is factually outdated — see CC-8 in [README.md](README.md#cross-cutting-items-affecting-this-module).
