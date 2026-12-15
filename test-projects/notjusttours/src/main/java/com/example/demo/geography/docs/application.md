# geography — Application Review
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 7 files reviewed · docs-only review, no code changed_
_Scope: `geography/internal/application/**` (CountryHandler, CityHandler, AreaHandler, LocationHandler, SiteHandler, ImportLocationsHandler, CoverImages)_

## What's already good
- All six handlers follow the root-interface + internal `…Handler` style to the letter: package-private `@UseCase` classes, constructor injection, `@Transactional` on every public method, typed `GeographyException` variants instead of bare `IllegalStateException`s.
- Every child-creating handler verifies the parent exists first (`CityHandler.java:33-35` checks the country, `AreaHandler.java:28-30` the city, `LocationHandler.java:29-31` and `ImportLocationsHandler.java:38-40` the area, `SiteHandler.java:30-32` the country), which is what keeps a raw-UUID hierarchy free of orphans without DB foreign keys.
- `ImportLocationsHandler` is a genuinely nice batch design: one transaction for a consistent report, per-row skip-and-report for domain-rule violations, and up-front slug de-duplication against both the DB and earlier rows in the same batch (`ImportLocationsHandler.java:61`) so the unique constraint can never abort a half-done import.
- `CoverImages` reuses the app-wide media flow correctly: synchronous upload through `UploadMediaUseCase`, asynchronous delete via `MediaEvent.DeleteRequested` — and because the media side listens with `@ApplicationModuleListener` (after-commit), a rolled-back geography transaction never deletes the old image it still references.

## Findings

### Logic & correctness

#### A1 [LOW] Slug/ISO exists-then-save race surfaces as 500 instead of 409 ✅ Fixed 2026-08-04

> **What landed:** `GeographyExceptionAdvice` maps `DataIntegrityViolationException` → 409 `ALREADY_EXISTS` (every unique constraint in this module is a slug or the ISO code), mirroring the excursionref/transferref advices.
- **Where:** `geography/internal/application/CountryHandler.java:32-38`, `CityHandler.java:37-39`, `AreaHandler.java:32-34`, `LocationHandler.java:33-35`, `SiteHandler.java:35-37`
- **Problem:** Uniqueness is checked with `existsBy…` and then the row is saved in the same transaction. Two concurrent creates with the same name both pass the check; the loser hits the DB unique constraint and the resulting `DataIntegrityViolationException` is not handled anywhere in the module, so the admin gets a 500 instead of the 409 `ALREADY_EXISTS` the controllers map for `SlugAlreadyExists`.
- **Fix:** Catch `DataIntegrityViolationException` around `save` (or in a module advice) and rethrow `GeographyException.SlugAlreadyExists`/`IsoCodeAlreadyExists`. The DB constraint stays the source of truth.
- **Effort:** S

#### A2 [LOW] Uploaded cover image is orphaned if the transaction rolls back ✅ Fixed 2026-08-04

> **What landed:** `CoverImages.upload` registers a `TransactionSynchronization` that delete-requests the just-uploaded media id on `STATUS_ROLLED_BACK`, from a fresh `REQUIRES_NEW` transaction (the module-listener delete flow only fires after a commit) — same compensation shape as the supplier/excursionref/transferref image flows.
- **Where:** `geography/internal/application/CountryHandler.java:40-43, 66-74`, `CityHandler.java:41-44, 67-75`
- **Problem:** `coverImages.upload(...)` runs inside the geography transaction and writes the binary to the media store immediately. If the transaction then rolls back (slug race at `save`, any later failure), the media DB row rolls back with it but the stored blob does not — and the media sweepers that would reclaim it are disabled by default (CC-9). The asynchronous delete of the *previous* image is safe (after-commit listener); only the *new* upload lacks compensation.
- **Fix:** Register a `TransactionSynchronization` in `CoverImages.upload` that publishes `MediaEvent.DeleteRequested.ById(newId)` on `STATUS_ROLLED_BACK`, or move the upload after the cheap invariant checks and accept the residual window with a note.
- **Effort:** M

#### A3 [LOW] Import contract: a bad Row from a non-web caller aborts the whole batch ✅ Fixed 2026-08-04

> **What landed:** the `Location.add`/`save` pair is wrapped in `try/catch (IllegalArgumentException | NullPointerException)` recording a skipped outcome (and releasing the row's slug back to the batch), so the documented skip-and-report contract holds for callers that bypass the parser's pre-validation.
- **Where:** `geography/internal/application/ImportLocationsHandler.java:67-69` vs `geography/ImportLocationsUseCase.java:8-12`
- **Problem:** The public interface promises "a row that violates a domain rule is skipped and reported rather than aborting the whole import", but `Location.add` can throw `IllegalArgumentException` (one-sided or out-of-range coordinates, null type). Today the only caller — `AreaLocationsImportController` — pre-validates all of that in the parser, so the promise holds in practice; any future direct caller of the public use case passing an unchecked `Row` rolls back the entire batch, contradicting the documented contract.
- **Fix:** Wrap the `Location.add(...)`/`save` pair in `try/catch (IllegalArgumentException e)` and record `Outcome.skipped(row.rowNumber(), e.getMessage())`.
- **Effort:** S

### Organization

#### A4 [LOW] No way to correct a location's contact details after creation ✅ Fixed 2026-08-04

> **What landed:** `Location.updateContact` (same all-or-nothing coordinate validation as `add`; both null clears the pin), the `LocationUseCase.UpdateContact` command, and a `contact` block on the PATCH endpoint — a wholesale replacement of coordinates/address/phone, omitted entirely to leave contact details untouched. Recorded in `API-CHANGES-FOR-FRONTEND.md`.
- **Where:** `geography/LocationUseCase.java:13-22`, `geography/internal/domain/location/Location.java:91-113`
- **Problem:** Coordinates, address and phone are settable only at creation. The use case (and therefore the admin PATCH endpoint) offers rename / change-type / change-state, so fixing a typo'd address or moving a pin requires deleting nothing (there is no delete either) — the record is simply stuck. `Site`, by contrast, has `setCoordinates`.
- **Fix:** Add an `UpdateContact` command (coordinates all-or-nothing, address, phone) mirroring the existing validation in `Location.add`, wire it through `LocationHandler` and the PATCH endpoint.
- **Effort:** M

### Performance

#### A5 [MED] Bulk import is unbounded — rows, events and report all scale with the upload ✅ Fixed 2026-08-04

> **What landed:** `ImportLocationsHandler.MAX_ROWS = 1000` (rejected with a 400-mapped message; documented on `ImportLocationsUseCase`), the xlsx parser stops at the same ceiling, and the import endpoint caps the upload at 5 MB (W8).
- **Where:** `geography/internal/application/ImportLocationsHandler.java:47-72`
- **Problem:** The loop imports every parsed row in one transaction with no ceiling. Each `locations.save` registers a `LocationStateChanged` event; besides the cache-eviction listener (cheap, after-commit), the transfers module subscribes an `@ApplicationModuleListener` to the whole `GeographyEvent` supertype, so **every imported row also writes an `event_publication` row in the same transaction** and later triggers an async no-op. A 50k-row sheet means 50k inserts + 50k event-publication inserts + a 50k-element JSON report, all in one request. Combined with the missing upload-size guard on the web side (queries-web.md W8) this is the module's most realistic way to fall over.
- **Fix:** Enforce a row cap in the handler (e.g. reject `command.rows().size() > 1_000` with a typed exception the controller maps to 400) and document the limit on `ImportLocationsUseCase`. Optionally chunk saves with `saveAll` semantics; the event volume then stays bounded by the cap.
- **Effort:** S

## Minor items (uncurated)
- `CountryHandler.create` normalizes the ISO code locally for the exists-check (`CountryHandler.java:31`) and then hands the raw `command.isoCode()` to `Country.register`, which normalizes again via `normalizeIso` — correct but duplicated; pass the normalized value through.
- The slug is derived from `command.name().get(Language.ENGLISH)` in four handlers; if English were ever missing (only possible for callers bypassing `@Valid`) `get` throws `IllegalStateException`, which no controller maps — a `GeographyException` variant would be more consistent.
