# shared — Module Improvement Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 31 files reviewed (30 main + 1 test) · docs-only review, no code changed_
_Scope: `shared/**` (domain, domain/money, domain/i18n, inputs, annotations, infrastructure, web) plus verification spot-reads of consumers (Money arithmetic call sites, `Translated` JSON/converter usage, `Result` call sites) and a live `ModularityTests` run._

## Purpose

The open shared kernel every module compiles against: the app-wide error channel (`Result`), the money vocabulary (`Money`, `Currency`), the i18n model (`Translated` + four Bean-Validation constraints), validated input VOs (`Email`, `UserName`, `UserPassword`), the `@UseCase`/`@Queries` stereotypes, `Page`, app-wide infrastructure switches (`@EnableCaching`, `@EnableScheduling`, the Hibernate Jackson-3 JSON format mapper), and two cookie-based argument resolvers (`@SelectedCurrency`, `@Accommodation`). Nothing here has its own persistence; its blast radius is everything else's.

## Current-state map

```
shared/                     @ApplicationModule(type = OPEN); bare package-info (no Javadoc)
├─ Page                     generic page record (root package, not domain/)
├─ domain/                  Result (sealed Success/Failure)
│  ├─ money/                Money (@Embeddable record, HALF_UP @ fractionDigits) · Currency (enum, 4 codes)
│  └─ i18n/                 Translated<T> (class, no equals) · TranslatedStringConverter (own JsonMapper)
│                           RequiredLanguages / SupportedLanguages / NoBlankTranslations / TranslationLength
│                           LanguageScope + LanguageSets — all import the language module's public API
├─ inputs/                  Email, UserName, UserPassword (self-validating records)
├─ annotations/             @UseCase, @Queries (meta-@Service with @AliasFor)
├─ infrastructure/          CacheConfig, SchedulingConfig, SharedJsonMapper, JacksonJsonFormatMapper, HibernateJsonConfig
└─ web/                     @SelectedCurrency resolver (imports currency module) · @Accommodation resolver (dependency-free)
```
Tests: 1 file (`TranslatedStringConverterTest`) for the whole kernel.

## Top priorities

1. **F1 [HIGH]** ✅ **Fixed 2026-07-26** — ~~`Money` has no multiply/percentage/divide/allocate~~; the kernel owns the rounding policy again and the ~15 hand-rolled call sites go through it (`allocate` splits in minor units, so parts always sum back to the whole).
2. **F2 [HIGH]** ✅ **Fixed 2026-07-26** — ~~`Translated` has no `equals`/`hashCode`~~; value equality now delegates to the translations map, so embedding records compare by value and Hibernate's flush-time snapshot comparison can report "unchanged".
3. **F9 [MED]** `UserPassword` policy is min-8 + one uppercase only — no digit/symbol, no maximum length, no breach check (canonical write-up here).
4. **F3 [MED]** `Result` makes discarding failures the path of least resistance — success-only accessors, no error accessor, no `orElseThrow` (feeds CC-2).
5. **F6 [MED]** The kernel imports the `language` and `currency` feature modules — dependency direction inverted for the one module everything depends on.

## What's already good

- `Money`'s core contract is exactly right: normalisation to `Currency.fractionDigits()` with a documented rounding mode in the compact constructor (`domain/money/Money.java:32-36`) makes value equality well-defined, and `add`/`subtract`/`compareTo` all hard-fail on currency mismatch (`Money.java:75-81`) — no silent cross-currency arithmetic is possible through the VO.
- `JacksonJsonFormatMapper.toString` serialises with the *declared* type (`infrastructure/JacksonJsonFormatMapper.java:42-46`) so `@JsonTypeInfo` discriminators on polymorphic JSON columns survive — a subtle bug pre-empted and explained in place; `HibernateJsonConfig` wiring it through a static holder to dodge EMF bootstrap ordering is honestly reasoned (`infrastructure/SharedJsonMapper.java:15-17`).
- The i18n constraint validators degrade gracefully: `ObjectProvider<LanguageQueries>` + `LanguageSets.active(...)` returning `Optional.empty()` gives each validator an explicit standalone-test fallback (`domain/i18n/LanguageSets.java:24-32`), and all four produce per-language violation messages instead of a bare boolean.
- `AccommodationArgumentResolver.parse` is a model cookie parser: strict prefix/separator/UUID checks, malformed ⇒ `null`, documented `null` vs `Optional` parameter contract, zero module dependencies (`web/AccommodationArgumentResolver.java:54-73`).
- `SchedulingConfig`'s static `BeanFactoryPostProcessor` marking `applicationTaskExecutor` primary (with the ambiguity rationale spelled out) is a neat, minimal fix for the `taskScheduler`-as-`TaskExecutor` clash (`infrastructure/SchedulingConfig.java:21-28`); `UserPassword.toString()` redaction (`inputs/UserPassword.java:27-30`) and `Email` normalisation are the right defaults.

## Findings

### Logic & correctness

#### F1 [HIGH] `Money` offers no multiplication, percentage, division or allocation — price math is scattered over raw `BigDecimal` with inconsistent rounding ✅ Fixed 2026-07-26
- **Where:** `shared/domain/money/Money.java:59-67` (arithmetic API ends at `add`/`subtract`); consumer evidence: `payment/internal/ProcessorFees.java:26`, `finance/internal/application/SettlementService.java:96` (hard-codes `setScale(2, HALF_UP)` instead of `fractionDigits()`), `SettlementService.java:131` (scale-10 division), `catalog/internal/domain/commercials/ExcursionCommercials.java:556-561` (`movePointLeft(2)` percentages), `booking/internal/domain/ExcursionBooking.java:296-310`, `booking/internal/domain/TransferBooking.java:153,185`, `cart/MarkedUpPrice.java:19`, `catalog/internal/domain/commercials/pricing/GroupBracket.java:38`, `catalog/internal/domain/commercials/offer/OfferType.java:85`.
- **Problem:** Every quantity/percentage/split operation in the codebase unwraps `amount()`, does raw `BigDecimal` math, and re-wraps with `Money.of(...)`. The rounding policy the kernel promises (HALF_UP at the currency's fraction digits) is therefore re-decided at 15+ call sites, and they already disagree: hard-coded scale 2, `movePointLeft`, ad-hoc division scales. Proportional splits (`ExcursionBooking.java:296`) also have no penny-safe allocation, so summed parts can drift from the total. This is the exact class of weakness the money VO exists to prevent.
- **Fix:** Add to `Money`: `multiply(long factor)`, `multiply(BigDecimal factor)`, `percentage(BigDecimal percent)`, `divide(long divisor)` (all rounding once, HALF_UP at `fractionDigits()`, documented), and `allocate(int parts)` / `allocate(int... ratios)` using largest-remainder so the parts always sum to the original. Migrate call sites opportunistically (that part is the consumers' work; the kernel API is the prerequisite).
- **Effort:** M
- **Fixed as:** `multiply(long)`, `multiply(BigDecimal)`, `percentage(long)`, `percentage(BigDecimal)`, `divide(long)` and `allocate(int)` / `allocate(int...)`, each rounding once, HALF_UP, at the currency's own `fractionDigits()`. `allocate` works in **minor units** rather than rounding each share: integer division plus a remainder handed out one unit at a time, so the parts sum back to the whole by construction (and in the amount's own direction, so a refund split never turns a cent into a charge). 20 unit tests, including a parameterised sums-back-to-the-whole sweep and a check that `percentage` agrees with the `movePointLeft` formula it replaces for every whole percentage 0–100.
- **Call sites migrated** (all behaviour-identical unless noted; full suite green): catalog `ExcursionCommercials` (both private helpers deleted), `GroupBracket.priceFor`, `OfferType.percentOff`; `cart/MarkedUpPrice.of`; `payment/ProcessorFees.estimate`; booking `ExcursionBooking.percentOf`/`scale`/`splitOff` and `TransferBooking.percentOf`/`legSalesShare`; finance `SettlementService`'s hard-coded `setScale(2)`.
- **One deliberate behaviour change:** `ExcursionBooking.splitOff` used to round each of the three amounts and subtract to get the remainder — conserving the total only because the caller remembered to subtract. It now uses `allocate(peeledPax, remainingPax)`, so conservation is structural. The cent can land on the other side of the split than before; nothing pinned it (the method had **no** test), and `ExcursionBookingSplitTest` now does.
- **Deliberately not migrated:** `PaymentSettlement.apportion` already does largest-remainder *and* floors each line at zero, a clamping rule `allocate` cannot express — folding it in would lose that. `SettlementService.rate` and the scale-10 ratios in `scale`/`legSalesShare` stay raw `BigDecimal`: they are **rates**, not amounts, and rounding them at 2 dp before applying them is exactly the bug to avoid. `MarkedUpPrice.sum`'s blended percentage is likewise a rate.


#### F2 [HIGH] `Translated` has no `equals`/`hashCode` — broken value equality for every record embedding it, and JSON/converter dirty checks can never report "unchanged" ✅ Fixed 2026-07-26
- **Where:** `shared/domain/i18n/Translated.java:17-51` (mutable-free class, identity equality only); usage evidence: `excursionref/internal/domain/bookingfield/BookingField.java:48-58` (three `@Convert(TranslatedStringConverter)` fields), `cart/BookingFields.java:50-51` (public contract record with `Translated` components), plus ~60 `@JdbcTypeCode(SqlTypes.JSON)` columns across 34 files whose VOs nest `Translated` (cart items, catalog content, content pages, transferref).
- **Problem:** Two concrete consequences. (a) Any record with a `Translated` component inherits identity comparison for that component, so two structurally identical values are never equal — `catalog/docs/domain-excursion.md:51` already recommends a change-detection fix that assumes "the parts are records/`equals`-capable", which silently does not hold for their `Translated` fields. (b) Hibernate snapshots JSON-mapped and converter-mapped basic attributes by deep copy and compares snapshot vs. current value with `equals` at flush time; with identity equality the comparison reports "changed" for a merely-loaded entity, causing spurious `UPDATE`s and false optimistic-lock/`@PreUpdate` activity on every read-write transaction that touches such an entity (verify with SQL logging on e.g. `BookingField`).
- **Fix:** Implement `equals`/`hashCode` delegating to the `translations` map (and add a `toString` while there). One-file change, immediately repairs every embedding record.
- **Effort:** S
- **Fixed as:** `equals`/`hashCode` delegating to the translations map, plus a `toString`. Equality is defined against any {@code Translated} via `instanceof` rather than an exact-class check — the class adds no state a subclass could vary, so that stays symmetric. A `null` map already normalises to empty in the constructor, so those two compare equal, which the test pins. 6 unit tests including a record-embedding case (the shape change detection relies on) and a map-key case. Full suite green — nothing depended on the old identity comparison.


#### F3 [MED] `Result`'s API makes swallowing failures the easiest option — success-side accessors only, no error accessor, no throw/adapt affordances
- **Where:** `shared/domain/Result.java:62-78` — `isSuccess`/`isFailure`/`getSuccess()`/`ifSuccess(...)` exist; there is no `getError()`, `ifFailure(...)`, `orElseThrow(Function<E,RuntimeException>)`, `mapError(...)` or `onFailure(...)` peek.
- **Problem:** The only ways to reach the error are a full `fold` or explicit pattern matching, while `getSuccess().orElse(...)`/`ifSuccess` discard it in one call — the asymmetry actively nudges callers toward dropping failures (CC-2 records that several endpoints do exactly that and return empty bodies). Even the disciplined consumer `cart/internal/order/application/ApplyPromoUseCase.java:68` has to write `result.getSuccess().orElseThrow()`, throwing a bare `NoSuchElementException` that loses the typed error entirely.
- **Fix:** Add the failure-side mirror: `getError(): Optional<E>`, `ifFailure(Consumer<E>)`, `orElseThrow(Function<? super E, ? extends RuntimeException> mapper)`, `mapError(Function)`. Optionally deprecate bare `getSuccess()` in favour of `fold`/`orElseThrow` on request paths.
- **Effort:** S

#### F4 [LOW] Stored and serialised language keys are Java enum *names* — one renamed/removed `Language` constant makes rows unreadable
- **Where:** `shared/domain/i18n/TranslatedStringConverter.java:31-33` and `shared/infrastructure/JacksonJsonFormatMapper.java:34`; shape pinned by `src/test/java/com/example/demo/shared/domain/i18n/TranslatedStringConverterTest.java:19` (`"ENGLISH"`, `"GERMAN"` keys).
- **Problem:** `Translated`'s map keys serialise as enum names, not the ISO codes `Language.code()` provides. Jackson 3 throws on an unknown enum map key by default, so removing or renaming a `Language` constant turns every stored row containing that key into a load-time failure (entity unreadable, not just one translation lost). The enum is closed and additive today, so this is latent — but the failure mode is total.
- **Fix:** Either document "constants are append-only, never rename" on `Language` and the converter, or (better, needs a data migration) key by ISO code and configure the converter/format-mapper mapper to drop unknown keys instead of throwing.
- **Effort:** M

#### F5 [LOW] `Email` lowercases with the default locale — Turkish-locale JVMs corrupt addresses containing `I`
- **Where:** `shared/inputs/Email.java:20` (`value.trim().toLowerCase()`).
- **Problem:** `toLowerCase()` is locale-sensitive: on a `tr-TR` default locale, `"INFO@X.COM"` becomes `"ınfo@x.com"` (dotless ı), a different address that will fail lookups/uniqueness against data written under another locale. Normalisation of a protocol identifier must be locale-independent.
- **Fix:** `value.trim().toLowerCase(Locale.ROOT)`.
- **Effort:** S

### Organization

#### F6 [MED] The kernel depends on two feature modules — `language` (i18n validators) and `currency` (currency resolver) — inverting the dependency direction for everything downstream
- **Where:** `shared/domain/i18n/Translated.java:3`, `LanguageSets.java:3-5`, `LanguageScope.java:3`, `SupportedLanguages.java:9-10`, `RequiredLanguages.java:9-10`, `NoBlankTranslations.java:9`, `TranslationLength.java:9` (import `language`'s `Language`/`LanguageQueries`/`LanguageView`/`LanguageQueryInput`); `shared/web/SelectedCurrencyArgumentResolver.java:3` and `SelectedCurrencyWebConfig.java:3` (import `currency.CurrencyQueries`).
- **Problem:** `shared ↔ language` and `shared ↔ currency` are bidirectional (both feature modules import shared types throughout). `ModularityTests` passes today — re-run and confirmed during this review; the OPEN module type keeps Modulith from flagging it — but nothing else about the situation is kernel-like: shared cannot be compiled or unit-tested without two feature modules, any `language`/`currency` public-API change ripples through the module every other module depends on, and the design is asymmetric with itself (the `Currency` *enum* was moved into `shared/domain/money`, while `Language` stayed in its module).
- **Fix:** Two-step inversion: (1) move the `Language` enum into `shared/domain/i18n` mirroring `Currency` (mechanical, wide but shallow — it is imported by 40+ files either way); (2) define tiny SPI ports **in shared** — e.g. `ActiveLanguages { Set<Language> active(LanguageScope) }` and `SalesCurrencyResolver { Currency resolve(String code) }` — implemented by the `language`/`currency` modules and consumed by the validators/resolver via `ObjectProvider`, which they already use. If OPEN is kept afterwards (reasonable for a shared kernel), consider `@NamedInterface`s exposing `domain`, `inputs`, `annotations`, `web` while making `infrastructure` internal, so `SharedJsonMapper.INSTANCE` and the app-wide config switches stop being public API by accident — a modest win, only worth doing alongside this restructuring.
- **Effort:** L

#### F7 [MED] `TranslatedStringConverter` builds its own `JsonMapper`, bypassing the "single shared mapper" invariant `SharedJsonMapper` exists to enforce
- **Where:** `shared/domain/i18n/TranslatedStringConverter.java:21` (`private static final ObjectMapper MAPPER = JsonMapper.builder().build();`) vs. `shared/infrastructure/SharedJsonMapper.java:6-8` (Javadoc: "The single Jackson 3 JsonMapper instance shared by **every** path that (de)serializes our JSON value objects, so the stored shape can never drift").
- **Problem:** The converter is precisely such a path (it persists `Translated<String>` columns) yet uses a private mapper. Both are default-built today so no drift exists, but the invariant is now enforced by coincidence: any future customisation of `SharedJsonMapper.INSTANCE` (naming strategy, module, inclusion rules) silently forks the stored shape between converter-mapped text columns and format-mapper JSON columns — and the `SharedJsonMapper` Javadoc is already factually wrong.
- **Fix:** Replace the private `MAPPER` with `SharedJsonMapper.INSTANCE`.
- **Effort:** S

### Readability

#### F8 [LOW] `Money`'s Javadoc recommends a persistence option the project's own JSON setup contradicts
- **Where:** `shared/domain/money/Money.java:20-24` ("…or `@JdbcTypeCode(SqlTypes.JSON)` to persist the whole value as JSONB").
- **Problem:** `Money` is `@Embeddable`, and this codebase has already established (it is why `HibernateJsonConfig`/`JacksonJsonFormatMapper` exist, and it is recorded as a hard-won trap) that mapping an `@Embeddable` type directly as a JSON column takes Hibernate's structured/aggregate-JSON path, which bypasses the Jackson format mapper — producing a column shape different from the Jackson one used everywhere else, with known field-loss pitfalls. Nested inside other JSON VOs `Money` is fine (Jackson handles it); the *top-level* mapping the Javadoc suggests is the one configuration that misbehaves. Kernel Javadoc is load-bearing guidance; this line invites the trap.
- **Fix:** Rewrite the paragraph: recommend `@AttributeOverride` column embedding; explicitly warn that direct `@JdbcTypeCode(SqlTypes.JSON)` on an `@Embeddable`-typed attribute bypasses the shared Jackson mapper and must not be used (nesting inside non-embeddable JSON VOs remains fine).
- **Effort:** S

### Security

#### F9 [MED] `UserPassword` policy is min-8 + one uppercase — no digit/symbol requirement, no maximum length, no breach check (canonical write-up)
- **Where:** `shared/inputs/UserPassword.java:13-25` (`MIN_LENGTH = 8`; sole content rule at `:22-24` is `noneMatch(Character::isUpperCase)`).
- **Problem:** The entire platform password policy (admin, supplier and customer accounts all funnel through this VO) is: 8+ chars with one uppercase. `"Password"`, `"Aaaaaaaa"` and `"Qwerty12"` pass; a 28-character all-lowercase passphrase is rejected — the single composition rule filters strong passwords more effectively than weak ones. There is no maximum length, so arbitrarily large strings reach the bcrypt encoder (bcrypt only reads the first 72 bytes, and recent Spring Security `BCryptPasswordEncoder` versions reject >72-byte inputs with an exception rather than a 400-mapped validation error). No common-password/breach screening exists anywhere in the pipeline.
- **Fix:** In this VO: raise `MIN_LENGTH` to 10–12, add `MAX_LENGTH` (e.g. 64–72, validated here so it fails as a 400 not an encoder exception), and replace the lone uppercase rule with either NIST-style length-only + a deny-list of the top-N common passwords, or a conventional 3-of-4 class rule. Keep the redacted `toString`.
- **Effort:** S

#### F10 [LOW] Healed `currency` cookie is written without `SameSite` or `Secure` attributes
- **Where:** `shared/web/SelectedCurrencyArgumentResolver.java:81-85`.
- **Problem:** The resolver sets a 1-year cookie with only path/max-age/httpOnly(false). Without an explicit `SameSite` the browser default applies (inconsistent across browsers), and without `Secure` the preference can be set/read over plaintext. It is a low-sensitivity display preference — but it is also the only cookie this codebase writes outside the security module, so it should model the correct shape.
- **Fix:** `cookie.setAttribute("SameSite", "Lax")` (Servlet 6+) and set `Secure` when the request is (or via a profile flag); or build a `ResponseCookie` and add it as a header.
- **Effort:** S

## Minor items (uncurated)

- `shared/Page.java:15` sits in the module root while every other domain type lives under `domain/`; it also does no `List.copyOf` and no `page/size/total` bounds checks — harmless for a response record, but it is public API.
- `shared/domain/i18n/Translated.java:24` — `Map.copyOf` throws a raw `NullPointerException` when a JSON body contains a `null` translation value (`{"ENGLISH": null}`), surfacing as an opaque deserialization error; the `v == null` branches in `RequiredLanguages.Validator.isSupplied` (`RequiredLanguages.java:109-111`) and `NoBlankTranslations` (`NoBlankTranslations.java:64`) are consequently unreachable for real `Translated` instances.
- `shared/inputs/Email.java:14` — the pragmatic pattern accepts trailing-dot domains (`a@b.c.`); fine for the documented "pragmatic shape", worth a test pinning intent.
- `shared/domain/Result.java:8` — Javadoc is a single line for the most-used type in the codebase; well below the module's own documentation bar (contrast `Money`, `RequiredLanguages`).
- `shared/domain/i18n/Translated.java:30-36` — `get()` throws `IllegalStateException` when English is missing; fail-fast is defensible, but the contract ("read paths 500 on English-less content") deserves a sentence in the Javadoc since validators only enforce English on *new* writes.

## Cross-cutting items affecting this module

- **CC-2** — the kernel side of the error-contract problem is F3: `Result` (`shared/domain/Result.java:62-78`) offers no failure-side accessors, which is what makes the "endpoint discards `Result` failure and returns an empty body" pattern cheap for consumers.
- **CC-7** — the kernel every module depends on has exactly one test file (`src/test/java/com/example/demo/shared/domain/i18n/TranslatedStringConverterTest.java`). `Money` normalisation/arithmetic/currency guards, `Result`, `Email`, `UserName.of` splitting, `UserPassword`, all four i18n validators and `AccommodationArgumentResolver.parse` are untested here and only exercised incidentally as fixtures in consumer tests (e.g. `cart`'s order/domain tests import `Money`/`Translated`/`Result`). All are plain-JUnit testable in an afternoon; F1/F2 fixes should land with these tests.
- **CC-8** — `shared/package-info.java:1-7` is a bare `@ApplicationModule(type = OPEN)` with zero Javadoc: the shared kernel, uniquely, has no module-level documentation stating what belongs here and what must not (the F6 inversion shows the boundary rule is needed in writing).

## Notes for the root summary

- The `Language` enum living in the `language` module (vs. `Currency` in shared) is the root cause of F6; moving it is a cross-module decision that touches 40+ files.
- Consumer-side Money re-implementations (finance `SettlementService` hard-coded scale 2, catalog `movePointLeft` percentages, booking proportional splits) are each candidates for module-local findings once F1 lands; they were cited here only as evidence of the kernel gap.
