# content — Domain Review

_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 34 files reviewed · docs-only review, no code changed_
_Scope: `content/internal/domain/**` (PageContent + port, `faq/`, `pages/` incl. `homepage/`, `aboutpage/`, `auth/`)_

## What's already good

- The polymorphic section design is well-reasoned and documented: `@JsonTypeInfo`/`@JsonSubTypes` registry with an explicit, correct justification for *not* sealing `Section` (`pages/Section.java:27-29`), stable per-instance `key` vs `type` discriminator carefully distinguished (`Section.java:50-56`), and every section type has a JSON round-trip test.
- `PageContent` is a textbook single-document aggregate: wholesale replace as the only mutation, `@Version` optimistic locking, `registerEvent` in both creation and mutation paths (`PageContent.java:56,67`), defensive copies in and out, plain repository port with exactly the two methods the module needs.
- `Translations.of` forces a value for every `Language` positionally (`pages/Translations.java:17-32`) — adding a 13th language breaks compilation of every default, which is exactly the right failure mode for "defaults ship complete". Verified: 12 params match the 12 `Language` constants.
- `FaqDefaults` uses hand-fixed stable UUIDs (`faq/FaqDefaults.java:15-20`) so re-seeding is idempotent and page pins survive restarts; `FaqSection` is the one section that validates itself (`homepage/FaqSection.java:26-32`).

## Findings

### Logic & correctness

#### D1 [MED] Stored section JSON has no evolution strategy
- **Where:** `content/internal/domain/pages/Section.java:31-47`; `content/internal/domain/PageContent.java:38-40`
- **Problem:** Saved pages persist the section records verbatim as `jsonb`. Jackson 3 ignores unknown properties by default, so renaming a record component (e.g. `subheadline` → `subtitle`) makes every previously saved page deserialize `null` for the new field — admin-entered copy in 12 languages vanishes silently, with no error and no migration hook. Removing or renaming a `@JsonSubTypes` id is worse: `findByKey` then throws on the whole row, taking down both the storefront page and the admin editor for that page.
- **Fix:** Treat discriminator names and record component names as a persisted schema: say so in a comment on `@JsonSubTypes`; on any rename add `@JsonAlias` for the old name; consider a startup sanity check that re-reads every `page_contents` row and logs (not fails) rows that no longer bind cleanly.
- **Effort:** S

#### D2 [MED] Section invariants are documented but not enforced by the records
- **Where:** `content/internal/domain/pages/Section.java:50-56` (the contract); `content/internal/domain/pages/homepage/Hero.java:16-18` (representative — no compact constructor); `content/internal/domain/pages/homepage/FaqSection.java:26-32` (the only validated section)
- **Problem:** Every section record except `FaqSection` accepts a null/blank `key`, and `visible` is a primitive `boolean` so Jackson defaults it to `false` when the property is omitted — a sparse admin payload silently hides sections or creates key-less sections that the image editor can never address. Duplicate keys resolve to the first match in `PageSectionImages.findSection` (`application/PageSectionImages.java:78-83`), so edits land on the wrong section.
- **Fix:** Add compact constructors (or one shared `Sections.requireKey(key)` helper) rejecting blank keys in each record; enforce per-page key uniqueness at save time (see application.md A5). Consider `Boolean visible` + explicit default if "omitted must not mean hidden".
- **Effort:** M (14 records, mechanical)

### Organization

#### D3 [LOW] Duplicated leaf records across the page packages
- **Where:** `homepage/WhyChooseUs.java:25` (`Feature`) ≡ `aboutpage/AboutValues.java:20` (`Value`) — identical shape (`visible`, `icon`, `title`, `body`); `homepage/WhyChooseUs.java:32` (`Stat`) vs `aboutpage/AboutStats.java:19` (`Stat`) — differ only by `visible`; `homepage/HowItWorks.java:25` (`Step`) vs `aboutpage/AboutJourney.java:21` (`Milestone`) — differ only by `number`/`year`.
- **Problem:** The focus question "34 domain files for 3 page types — over-modeled?" deserves a verdict: the *typed per-page section model is the right call* (compile-checked content, per-type JSON tests, defaults machinery) and a generic map-based page design would lose all of that for no real win. The genuine duplication is only at the leaf level, where near-identical nested records are re-declared per page.
- **Fix:** Promote the shared leaves next to `Image`/`Link` in `pages/` (e.g. `IconCopy(visible, icon, title, body)`, `Stat(visible, value, label)`) and reuse them; do **not** genericize the sections themselves. Note this changes nothing on the wire (same component names) so stored JSON is unaffected — verify with the existing round-trip tests.
- **Effort:** S

#### D4 [LOW] ~1,900 lines of marketing copy compiled into the domain
- **Where:** `homepage/Hero.java:24-82`, `auth/AuthAside.java:25-245`, `faq/FaqDefaults.java:26-187`, and every other `defaults()` body
- **Problem:** The domain packages are dominated by copy, not model — a copy tweak is a recompile + redeploy, and content diffs drown structural changes. (The counterweight is real: positional `Translations.of` gives compile-time completeness per language, which resource files lose.)
- **Fix:** If copy churn stays rare, keep as-is — it is defensible. If admins/marketing start requesting default-copy changes, move `defaults()` to classpath JSON deserialized through the existing `Section` machinery, with a test asserting every `Language` key is present (the JSON round-trip tests already prove the plumbing).
- **Effort:** M

#### D5 [LOW] Two event-publication styles in one module
- **Where:** `content/internal/domain/PageContent.java:56` (aggregate `registerEvent`) vs `content/internal/application/CreateFaqUseCase.java:29`, `DeleteFaqUseCase.java:28`, `SetFaqActiveUseCase.java:36` (use-case `ApplicationEventPublisher`)
- **Problem:** `Faq` is a plain `@Entity` (not `AbstractAggregateRoot`), so every FAQ use case must remember to publish `FaqEvent.Changed` itself — a future FAQ use case (e.g. the missing edit, application.md A4) can forget and leave the storefront cache permanently stale. The page side gets this for free from the aggregate.
- **Fix:** Either extend `AbstractAggregateRoot` on `Faq` and `registerEvent` inside `activate()`/`deactivate()`/`create` (delete still needs a use-case publish — Spring Data only drains events on `save`), or leave as-is with a one-line comment on `Faq` explaining why events live in the use cases.
- **Effort:** S

### Readability

#### D6 [LOW] `AboutStats.Stat` is the only leaf without a `visible` toggle
- **Where:** `content/internal/domain/pages/aboutpage/AboutStats.java:19` vs `homepage/WhyChooseUs.java:32`
- **Problem:** Every other list leaf in the module (cards, features, steps, quotes, values, milestones, members, why-choose-us stats) is independently hideable; an admin hiding one about-page stat must delete it instead. The asymmetry looks like an oversight, not a decision.
- **Fix:** Add `visible` (defaulting old rows via the Jackson-ignore behavior is safe here: missing → `false` would hide seeded stats, so default it `true` in a compact constructor reading a `Boolean`).
- **Effort:** S

#### D7 [LOW] `Page` is a stateless abstract class
- **Where:** `content/internal/domain/pages/Page.java:10-17`
- **Problem:** No state, no behavior beyond two abstract methods — an interface states the contract more directly and frees the six page classes from single-inheritance.
- **Fix:** Convert to an interface (`Homepage` etc. become `implements Page`); purely mechanical.
- **Effort:** S

## Minor items (uncurated)

- `PageDefaults.forKey`/`isRegistered` rebuild the full default section trees on every call — see queries-web.md Q2 for the memoization suggestion (the registry itself, `pages/PageDefaults.java:18-20`, is already static and immutable).
- `faq/Faq.java:44` — `sortOrder` has no `nullable = false` while every neighbor is explicit; `create.sql:32` also leaves it nullable.
- `UnknownPageException` (`pages/UnknownPageException.java:7`) is a fine domain exception but its Javadoc promises "mapped to 404 at the web edge" — true today in two controllers; keep in sync if a module advice arrives (queries-web.md W2).
