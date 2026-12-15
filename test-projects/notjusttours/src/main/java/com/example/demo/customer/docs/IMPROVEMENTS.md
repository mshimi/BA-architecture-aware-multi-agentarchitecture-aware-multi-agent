# customer — Improvement Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 17 files reviewed (16 module + 1 test) · docs-only review, no code changed_
_Scope: `customer/**` (root API, internal/{application, domain/profile, infrastructure, queries}) + `src/test/java/com/example/demo/customer/**`_

## Purpose

A customer's self-service profile — everything about a signed-up guest that is *not* identity/authentication (that stays in `iam`): contact details, communication opt-ins, travel proficiencies, personal details (nationality, birthdate), and locale defaults. The profile is keyed by the `iam` user id (1:1) and created by an idempotent listener on `IamEvent.UserRegistered`. Consumers: `security`'s session assembler reads `localePreferences` to seed a returning visitor's language/currency, and `cart` reads `prefillProfile` to pre-fill booking fields. The module is **event-in, query-out only** — it has no web layer and no use cases, which is the root of most findings below: a large part of the aggregate's surface is currently unreachable.

## Current-state map

```
customer/
├─ CustomerQueries.java             read API: localePreferences, prefillProfile (Optional-based)
├─ CustomerEvent.java               sealed; single ProfileStateChanged(userId) per mutation
├─ LocalePreferenceChanged.java     inbound event contract "published by the storefront" — has NO publisher (F2)
└─ internal/
   ├─ application/CustomerRegistrationListener.java   provisions profile on UserRegistered(CUSTOMER), idempotent
   │              CustomerPreferenceListener.java      syncs locale from LocalePreferenceChanged (never fires — F2)
   ├─ domain/profile/CustomerProfile.java              aggregate (AbstractAggregateRoot, id = iam user id)
   │              ContactDetails, CommunicationPreferences, TravelPreferences (@Embeddable records)
   │              ContactChannel, SkillLevel (enums), CustomerProfileRepository (plain port)
   ├─ infrastructure/CustomerProfileJpaRepository + CustomerProfileRepositoryAdapter (thin)
   └─ queries/CustomerQueriesHandler.java              maps aggregate → the two query records
   (NO web/ layer; NO use cases)
```

Tests: `CustomerRegistrationListenerTest` — `@ApplicationModuleTest` + `Scenario`, covers both listeners.

## Top priorities

1. **F1 (MED)** — ✅ resolved 2026-08-10: the profile GET + five PATCH endpoints landed; the mutators have real callers.
2. **F2 (MED)** — the locale-sync pipeline is half-built: `LocalePreferenceChanged` is never published anywhere, so `CustomerPreferenceListener` is dead in production. **The one still-open row** (2026-09-05 sweep).
3. **F3 (MED)** — ✅ resolved 2026-08-10: `CustomerRegistrationListener` erases the profile on `IamEvent.UserDeleted`.
4. **F4 (MED)** — ✅ resolved 2026-08-10: `UserRegistered` provisioning creates profiles for accounts that become customers.

## What's already good

- `CustomerRegistrationListener` is a model idempotent `@ApplicationModuleListener`: role-filtered, existence-checked, and race-safe by PK (a duplicate redelivery either short-circuits or fails the insert and re-checks on retry) — `internal/application/CustomerRegistrationListener.java:33-49`; the "sole creator keeps provisioning race-free" reasoning in its Javadoc is genuinely correct.
- Value-object modeling is clean and defensive: compact-constructor normalization in `ContactDetails` (blank→null, null channel→EMAIL) and `TravelPreferences` (null levels→NONE, blank notes→null), and `CustomerProfile.normalizeNationality` enforces uppercase ISO alpha-2 (`internal/domain/profile/CustomerProfile.java:168-177`).
- The test is the right shape for an event-driven module — `@ApplicationModuleTest` + `Scenario.publish(...).andWaitForStateChange(...)` rather than a full `@SpringBootTest` — and covers both listeners end-to-end against the DB.
- The read API deliberately excludes identity data (name/email stay on the `iam` principal) — `CustomerQueries.java:20-25` — a correct PII-minimizing boundary.

## Findings

### Logic & correctness

#### F1 [MED] The profile's entire editing surface is unreachable — `prefillProfile` can only ever return empty fields, opt-ins are frozen at defaults
- **Where:** `customer/internal/domain/profile/CustomerProfile.java:92-134` (`updateContact`, `updateCommunications`, `updateTravelPreferences`, `updatePersonalDetails`, `recordActivity` — verified zero callers anywhere in `src/main/java`); consumers that expect data: `customer/CustomerQueries.java:25` → `cart/internal/cart/application/AddCartItemUseCase.java:198,294`.
- **Problem:** With no web layer and no use case invoking the mutators, `phone`, `nationality` and `birthdate` can never be written, so the cart's booking-field pre-fill reads `Optional.of(PrefillProfile(null, null, null))` for every customer — the feature silently does nothing. Likewise `CommunicationPreferences` can never leave `defaults()` (a customer cannot opt into or out of anything), `TravelPreferences` is unreachable, and `lastActiveAt` is only ever set at creation despite its "drives re-engagement" Javadoc (`CustomerProfile.java:70`). This is staged work (the package-info admits web comes later), but the dead surface already has live consumers depending on it.
- **Fix:** add the storefront profile endpoints (`/api/customer/profile` GET/PUT mapping onto the four mutators via a `CustomerProfileUseCase`) and hand the API contract to the frontend; until then, mark the unreachable mutators' Javadoc as not-yet-wired so readers stop assuming the prefill works. Phone normalization ("deferred to the application edge", `ContactDetails.java:9-10`) must land with that edge.
- **Effort:** L

#### F2 [MED] `LocalePreferenceChanged` has no publisher — the locale-sync listener never fires in production and the event's Javadoc asserts a publisher that does not exist
- **Where:** `customer/LocalePreferenceChanged.java:9-10` ("published by the storefront when a signed-in user picks a language and/or currency" — a repo-wide search finds no `new LocalePreferenceChanged` outside the test), `customer/internal/application/CustomerPreferenceListener.java:24-35`.
- **Problem:** A signed-in user switching language/currency in the SPA never updates their profile; the saved preference stays whatever registration seeded, and `security`'s `SessionResponseAssembler` (`security/internal/web/SessionResponseAssembler.java:64`) re-seeds stale locale on every session. The only thing exercising the pipeline is `CustomerRegistrationListenerTest.syncsLocaleWhenAnAuthenticatedUserChangesIt`, which publishes the event by hand — the test proves the listener, not the feature.
- **Fix:** publish the event from the endpoint where an authenticated visitor changes locale (language/currency selection in the storefront API), or — if that endpoint doesn't exist yet — downgrade the record's Javadoc to "to be published by…" and track the wiring as pending; the contract itself is fine.
- **Effort:** M (needs the publishing edge; the customer side is done)

#### F4 [MED] Accounts upgraded to CUSTOMER via `UserRoleChanged` never get a profile; the aggregate Javadoc claims lazy creation that is implemented nowhere
- **Where:** `customer/internal/application/CustomerRegistrationListener.java:33-36` (the only creator; guards `event.role() != Role.CUSTOMER`), `iam/IamEvent.java:108` (`UserRoleChanged(userId, newRole, …)` — no customer listener), `customer/internal/domain/profile/CustomerProfile.java:30-32` ("The profile is created lazily (the first time the customer touches any of it / first authenticated activity), so existing accounts need no backfill" — false: `CustomerPreferenceListener` is a documented no-op when the profile is absent, and both queries return `Optional.empty()`).
- **Problem:** Any account that becomes a customer after registration (role change, or a pre-existing account from before this module) permanently has no profile: locale preferences are never stored, prefill never engages, and the class-level Javadoc actively misleads a maintainer into believing a safety net exists.
- **Fix:** either add an `@ApplicationModuleListener` on `IamEvent.UserRoleChanged` (`newRole == CUSTOMER` → same idempotent create as registration, no locale seed), or implement the documented lazy creation (`findById().orElseGet(createFor)` inside the preference listener and the future use cases) — then make the Javadoc match whichever is chosen.
- **Effort:** S

#### F5 [LOW] Every mutator fires `ProfileStateChanged` and bumps `updatedAt` even when nothing changed
- **Where:** `customer/internal/domain/profile/CustomerProfile.java:114-122` (`preferLanguage`/`preferCurrency` unconditionally), `:163-166` (`touch()` registers the event every call); resaved by `customer/internal/application/CustomerPreferenceListener.java:26-34`.
- **Problem:** Once F2 is wired, every locale ping (including re-selecting the current language) produces a no-op UPDATE plus an event; `recordActivity` would do the same per request if it ever gets a caller. Consumers of `ProfileStateChanged` ("CRM sync, marketing-list updater" per `CustomerEvent.java:8`) would see change signals with no change.
- **Fix:** guard the setters (`if (this.preferredLanguage == language) return;`), or at minimum guard `touch()` on actual mutation.
- **Effort:** S

### Organization

#### F6 [LOW] `CustomerQueriesHandler` lacks `@Transactional(readOnly = true)` — inconsistent with the codebase's query-handler convention
- **Where:** `customer/internal/queries/CustomerQueriesHandler.java:22-32` (compare `markup/internal/queries/MarkupQueriesHandler.java:23,33`).
- **Problem:** Sibling `@Queries` handlers declare read-only transactions; this one relies on the Spring Data method's implicit transaction. Harmless today (single repository call per method) but breaks the pattern a reader relies on and forfeits the read-only hint if a second call is ever added.
- **Fix:** annotate both methods (or the class) `@Transactional(readOnly = true)`.
- **Effort:** S

### Security

#### F3 [MED] No PII erasure path — the module ignores `IamEvent.UserDeleted`, retaining phone, birthdate, nationality and health-adjacent notes indefinitely
- **Where:** no listener for `iam/IamEvent.java:143` (`UserDeleted`) anywhere under `customer/`; retained data: `customer/internal/domain/profile/CustomerProfile.java:44-58` (phone via `ContactDetails`, nationality, birthdate) and `TravelPreferences.java:32-36` (`dietary_notes`, `accessibility_notes` — free-text fields that in practice hold health/disability information, i.e. GDPR special-category-adjacent data).
- **Problem:** `iam` publishes a first-class deletion event, but a deleted account's profile — the most PII-dense row in the system after `iam` itself — survives forever with no delete, no anonymization, and no retention policy. The repository port doesn't even expose a delete.
- **Fix:** add `deleteById(UUID)` to `CustomerProfileRepository` + adapter, and an idempotent `@ApplicationModuleListener` on `IamEvent.UserDeleted` that deletes (or anonymizes, if analytics need the shell) the profile. Consider the same for `UserSuspended` per policy.
- **Effort:** S

## Minor items (uncurated)

- Neither listener has a logger; a swallowed unsupported locale code (`CustomerRegistrationListener.java:52-72`) disappears without trace — one DEBUG line each would help, and matches the stated logging convention.
- `ContactChannel.displayName()` / `SkillLevel.displayName()` are currently unused surface (no web layer to render them); fine to keep, but they belong to the future views.
- `CustomerProfile.createdAt/updatedAt` (`CustomerProfile.java:74-75`) are the only fields without explicit `@Column` naming — cosmetic inconsistency with the rest of the entity.

## Cross-cutting items affecting this module

- **CC-4:** `db/create.sql:16` declares all `comm_*` columns as nullable `boolean` while `CommunicationPreferences` uses primitive `boolean` components — a hand-inserted or legacy row with NULLs would fail embeddable instantiation on load (the known ddl-auto/primitive trap); safe today only because the listener is the sole writer and always sets defaults.
- **CC-7:** 1 test class, but the *right* shape (`@ApplicationModuleTest` + `Scenario`, not `@SpringBootTest`); the queries handler and the aggregate's normalization rules (`normalizeNationality`) have no direct tests.
- **CC-8:** `customer/package-info.java:27-29` is stale — "Public API so far: `CustomerEvent` … use cases, query readers, persistence adapters and web come in a later pass" predates `CustomerQueries`, `LocalePreferenceChanged`, the queries handler and the JPA adapter, all of which now exist (web/use cases genuinely are still pending).
- **CC-9:** the `LocalePreferenceChanged` → `CustomerPreferenceListener` pipeline is wired-but-unfed (see F2) — the module-local instance of the register's dead/unwired theme.

_CC-1, CC-2, CC-3, CC-5, CC-6 do not manifest: the module has no web layer, no endpoints, no pagination, no tokens and no secrets._

## Notes for the root summary

- `iam` publishes a rich account-lifecycle event set (`UserDeleted`, `UserSuspended`, `UserRoleChanged`) that currently has no PII-owning consumers; a platform-wide data-erasure story (customer F3 here, plus media/notification analogues) should be coordinated once, not per module.
- The storefront locale-selection endpoint that should publish `LocalePreferenceChanged` (customer F2) doesn't appear to exist in any module — it needs an owner (likely `security`'s session surface or a small storefront preferences controller).
