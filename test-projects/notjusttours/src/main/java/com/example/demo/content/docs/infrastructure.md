# content — Infrastructure Review

_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 7 files reviewed · docs-only review, no code changed_
_Scope: `content/internal/infrastructure/**`_

## What's already good

- The revalidation listeners get the hard parts of async integration right: `@ApplicationModuleListener` (after-commit + async) so an admin save can never block or roll back on the webhook; failures are swallowed with a warn (a missed revalidation only delays a cache refresh); unconfigured URL/secret is a clean no-op for tests and cache-less deployments (`ContentCacheRevalidationListener.java:35-49`).
- Ports and adapters exactly per convention: package-private `FaqJpaRepository`/`PageContentJpaRepository` + `@Repository` adapters implementing the plain domain ports; no Spring Data types leak into `domain/`.
- `FaqSeeder` is a model seeder: `ApplicationRunner`, `@Transactional`, count-guarded idempotence, stable ids from `FaqDefaults`, and it has its own integration test.
- `FaqJpaRepository.findAllByOrderBySortOrderAscIdAsc` (`FaqJpaRepository.java:12-14`) adds the id tiebreak so display order is deterministic even with duplicate `sortOrder`s.

## Findings

### Logic & correctness

#### I1 [MED] Revalidation HTTP calls have no timeouts
- **Where:** `content/internal/infrastructure/ContentCacheRevalidationListener.java:25` and `:41-45`; `content/internal/infrastructure/FaqCacheRevalidationListener.java:25` and `:41-45`
- **Problem:** `RestClient.create()` uses the default request factory with no connect/read timeout. A hung frontend (mid-deploy, network partition) parks the Modulith async event-listener thread on the POST indefinitely; enough stuck events exhaust the listener executor and stall completion of *all* event publications, not just content's.
- **Fix:** Build the client once with explicit timeouts (e.g. `ClientHttpRequestFactorySettings` with ~2s connect / ~5s read, via `RestClient.builder().requestFactory(...)`) and inject it into both listeners — ideally as the shared revalidator of I2.
- **Effort:** S

### Organization

#### I2 [LOW] Two copy-pasted webhook listeners in one module
- **Where:** `content/internal/infrastructure/ContentCacheRevalidationListener.java:21-50` vs `FaqCacheRevalidationListener.java:21-50`
- **Problem:** The classes are identical except for the event type and the `/revalidate/content` vs `/revalidate/faqs` path — same fields, same guard, same try/catch, same Javadoc structure. Currency and language carry the third and fourth copies (root-summary note in `README.md`); within this module alone the duplication already doubles the maintenance surface (I1 must be fixed twice).
- **Fix:** Extract a small `FrontendRevalidator` (constructor takes url + secret, method `post(String path)`); each listener shrinks to the `@ApplicationModuleListener` method delegating with its path.
- **Effort:** S

#### I3 [LOW] Seeder resurrects deliberately deleted FAQs
- **Where:** `content/internal/infrastructure/FaqSeeder.java:31-34`
- **Problem:** The guard is `count() > 0`. An admin who intentionally deletes all FAQs (the admin API allows it) gets all six seeded questions back on the next restart — surprising, and invisible until the storefront shows them again.
- **Fix:** Either accept and document the behavior in the seeder Javadoc ("an empty table is treated as never-seeded"), or make seeding one-shot (e.g. keep at least a marker — simplest: seed only when the `faqs` table has never contained rows, tracked via a settings/flag row).
- **Effort:** S

### Performance

#### I4 [LOW] Primitive `@Version` defeats version-based newness detection
- **Where:** `content/internal/domain/PageContent.java:44` (`private long version;`) with `content/internal/infrastructure/PageContentJpaRepository.java:7`
- **Problem:** With an assigned String id and a *primitive* version, Spring Data cannot use the version for `isNew()` and falls back to id-null — which is never null here — so `save()` on a brand-new page routes through `em.merge()`: an extra SELECT before the INSERT on every first save. It also means the first-save race (application.md A8) only surfaces at flush as a PK violation rather than earlier.
- **Fix:** Change the field to `Long version` (Hibernate treats null as 0 on insert; Spring Data then persists new instances directly).
- **Effort:** S

## Minor items (uncurated)

- Both listeners react to the whole sealed event interface rather than the concrete record (`on(ContentEvent event)`, `ContentCacheRevalidationListener.java:36`) — deliberate and future-proof given the events exist to bust one cache; fine as is.
- `ContentEvent.PageContentSaved.pageKey` is delivered but unused by the listener (full-site revalidation regardless of page) — acceptable at this scale; if the frontend ever caches per page, pass the key through to `/revalidate/content`.
