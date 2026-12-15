# Product details and the next admin use cases

Date: 2026-09-09.

## Delivered: inspect a saved product

As an admin, I want to open a saved GetYourGuide product and inspect its content, options and configuration, so I can decide what to prepare next.

- Click a title in the product list, or choose **View product details** after creation.
- Route: `/admin/getyourguide/{environment}/{productId}`. Environment is part of the identity and is retained in links.
- Show local status, remote activity reference, creation/update dates, product version and ID.
- Display saved title and description in a selectable language, using the existing Translated representation. A missing translation is explicitly empty rather than silently replaced with another language.
- Display selected media references and previews, with a video player when the current source identifies the media as video.
- Show every child option, including title/description, source excursion, saved attendance mapping, local status, supplier identity and remote connection.
- Show saved pickup-group policy and effective transfer amount alongside the original member amounts and pickup windows. Current source data only supplies readable labels; it does not recalculate saved group prices.
- Show which configuration sections have stored values. If a stored schedule restricts departures, display its selected starting times and date ranges. Multiple starts remain within one option.
- Show explicit loading, missing-product, error/retry, empty-content and empty-option states.
- Source lookup failure does not hide the saved product or options. IDs remain available when source labels cannot be resolved.
- Viewing does not mutate the product, refresh source snapshots, assess live availability, activate sales or publish to GetYourGuide.

### Read API

`GET /api/admin/getyourguide/products/{productId}?environment=SANDBOX`

Requires an authenticated ADMIN and an explicit valid environment. Returns HTTP 200 with the saved detail projection and `Cache-Control: no-store`; missing products and wrong-environment IDs return 404. Invalid UUIDs/environments and a missing environment return 400.

The response includes product content, audit and version, plus owned option details. Configuration is a display summary of stored policies/presence, not a readiness report. Full retail calculations, ticket details and booking terms editors will follow with their actions.

The query reads the existing owner snapshot in one database query. No schema migration, domain annotations, new child repository, or imports of GYG into other business modules are introduced.

## Delivered: edit an existing draft

Product content/media editing, adding options, independent option wording, unused-draft removal and pickup-group splitting are implemented with domain transitions, transactional handlers, action endpoints and browser dialogs. See [stories, rules, API contracts and verification](DRAFT_EDITING.md).

Every action checks the owning product version and uses the shared retry journal. Options remain owned children.

## Schedule section delivered

The schedule part of UC-04 is implemented through ConfigureOptionScheduleUseCase: inheritance or one/more source starting times with optional date windows. See [schedule rules and verification](OPTION_SCHEDULE_CONFIGURATION.md). Other sections of ConfigureOptionUseCase remain future work.

## Pricing section delivered

Managed complete category/group prices and explicit source markup/commission policies are implemented through ConfigureOptionPricingUseCase. See [rules and validation](OPTION_PRICING_CONFIGURATION.md). Dated sample price preview is now implemented; FX remains deferred.

## Dated price preview delivered

The pricing slice of UC-06 is implemented by PreviewOptionPriceUseCase. See [dated sample rules and E2E results](DATED_PRICE_PREVIEW.md). Full ticket eligibility, GYG capacity and readiness remain deferred.

## Subsequent deliveries

| Order | Admin story | Existing contract | Dependencies / decisions |
|---|---|---|---|
| 5 | As an admin, I configure attendance, languages, source departure times, ticket categories, pricing mode and booking terms for each option. | `ConfigureOptionUseCase` (UC-04) | Schedule and pricing policy sections delivered. Implement attendance, ticketing and booking terms. Dated source quote composition and single-group transfer pricing are implemented for admin samples. Full ticket mapping, multiple-group allocation and FX remain future work. |
| 6 | As an admin, I inspect missing configuration and preview dated departures, prices, cutoff and availability before enabling sales. | `PreviewOptionUseCase` (UC-06) | Implement separate readiness, eligibility and dated-availability results. The new details page only reports stored facts and must not be mistaken for this preview. |
| 7 | As an admin, I assign or adjust GYG capacity for dates and departures. | `ConfigureInventoryAllotmentUseCase` (UC-05) | Agree pool binding and capacity units; protect active holds and confirmed commitments. A shared pool must not be counted separately for each option. Required before a meaningful capacity preview where channel allotments are used. |
| 8 | As an admin, I record GetYourGuide activity/option IDs and inspect their connection. | `RecordRemoteLinksUseCase` (UC-07) | Implement environment-scoped uniqueness, version checks and verification status. Recording IDs is a local action and does not publish or reactivate the remote listing. |
| 9 | As an admin, I enable, disable or archive local product/option sales with clear effects. | `EnableLocalSalesUseCase`; `DisableOrArchiveSalesUseCase` | Implement after readiness/eligibility rules. A disabled parent gates all children; disabling one child must not disable its siblings. Existing bookings retain their promises. |

Remote deactivation/reactivation, reservations, confirmations and booking operations follow after these prerequisites. Source-change listeners and catalog/excursion change reactions remain explicitly deferred as requested.

## Product stories for changes to child options

- When an option is added, edited, removed or split, the owning product is the unit of concurrency and persistence; its version and audit change together with the child change.
- Adding several start times to an option does not create extra option identities.
- A product's authored text and other options remain unchanged when one option's wording changes.
- Readiness may change after a child configuration edit, but local sales intent, remote connection and dated capacity are separate facts.
- Later source events must be designed separately. This delivery performs no automatic catalog-to-GYG refresh or sibling cascade.

## Original details-delivery verification

Passed: 5 admin query controller tests, 15 creation/detail PostgreSQL integration tests, and 1 module dependency direction test. The new configured-option fixture was corrected to use the repository's required caller-owned transaction before the passing integration rerun. Frontend TypeScript and GYG/route ESLint checks passed.

Browser checks used the existing six local Sandbox E2E drafts: navigation from a product title; saved matching/highest-price groups including EUR 5 + EUR 7 represented by EUR 7; current area names; selected video display; English/German switching with explicit missing translations; expanded option identifiers; empty content/media/options; and wrong-environment not-found handling. Read-only live API checks returned 200/no-store for an existing product, 404 for missing or wrong-environment identity, and 400 for a missing environment. No additional product was created by this work.
