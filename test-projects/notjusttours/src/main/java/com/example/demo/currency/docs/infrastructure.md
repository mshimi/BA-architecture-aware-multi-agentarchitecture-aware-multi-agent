# currency — Infrastructure Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 3 files reviewed · docs-only review, no code changed_
_Scope: `currency/internal/infrastructure`_

## What's already good

- **Textbook port/adapter split.** `CurrencyJPARepository` is package-private and used by exactly one class; `CurrencyCatalogRepositoryAdapter` is the only Spring-Data-aware type, and both files document *why* (`CurrencyJPARepository.java:8-10`, adapter `:8-11`) — the domain never sees a Spring Data type, matching the house rule precisely.
- **The event-publication mechanics are explained where they happen.** `CurrencyCatalogRepositoryAdapter.save` documents that `saveAll` over *all* members is what makes Spring Data drain each member's `AbstractAggregateRoot` events (`CurrencyCatalogRepositoryAdapter.java:12-15`) — saving only "changed" rows would risk missing registered events, so the whole-catalog write is a correct, deliberate choice at 4 rows, not an oversight.
- **The revalidation listener degrades safely by design.** `@ApplicationModuleListener` (async, after-commit) so the webhook can never roll back or slow an admin write; failures logged, not rethrown, with the rationale spelled out ("a missed revalidation only means the cache expires later"); a clean no-op when URL/secret are unconfigured (`CurrencyCacheRevalidationListener.java:17-21,39-41`).

## Findings

### Performance

#### I1 [MED] Revalidation webhook client has no timeouts and fires once per event ✅ Fixed 2026-08-03

> **What landed:** the webhook moved into `CurrencyFrontendRevalidator` (2s connect / 5s read), shared by the listener and the admin's manual `POST /revalidate-frontend`. The per-event fan-out stays accepted-and-idempotent, as the finding allowed.
- **Where:** `currency/internal/infrastructure/CurrencyCacheRevalidationListener.java:27` and `:37-47`
- **Problem:** The listener builds `RestClient.create()` with no connect/read timeout, so a hung frontend holds a Modulith async event-execution thread for the OS-level default (potentially minutes) per event — and because the listener subscribes to the whole `CurrencyEvent` supertype, a single `designateBase` over N sales currencies emits ~2N+2 events (`DisabledForSales` per member, `BaseChanged`, `Activated`), each with its own `event_publication` row and its own POST to the same `/revalidate/currencies` URL. The identical clone in the language module has the same flaw (root-summary note).
- **Fix:** Inject Boot's auto-configured `RestClient.Builder` and set `connectTimeout`/`readTimeout` (a few seconds is plenty for a cache-bust webhook). Debouncing the fan-out is optional at currency-admin frequency; the timeout is the part that matters.
- **Effort:** S

## Minor items (uncurated)

- `CurrencyJPARepository` breaks the house casing convention (`XJpaRepository`, cf. geography's `CountryJpaRepository`); cosmetic, but the reference module should match the pattern named after it.
- `CurrencyCatalogRepositoryAdapter.load()` uses `findAll()` with no lock; the concurrency consequences are covered in domain.md D2 — the fix (partial unique index, optional `@Version`) lands in schema + domain, not here.
