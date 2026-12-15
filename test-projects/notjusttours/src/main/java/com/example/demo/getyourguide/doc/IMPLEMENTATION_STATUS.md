# GetYourGuide admin implementation status

[Availability continuation review](AVAILABILITY_PLAN_REVIEW.md) records the plan package status, verification and remaining rollout work.

2026-09-14 continuation: [Sales lifecycle](SALES_LIFECYCLE.md) and [availability operations](AVAILABILITY_OPERATIONS.md) describe the new implementation. Verification is recorded in the continuation report; older pending lists below are historical.

Saved supplier endpoints (2026-09-13, availability infrastructure updated 2026-09-14):

- [x] Supplier product list, product details, pricing categories and add-ons: saved option identities/content/configuration and prepared prices; verified for shared and private options. [Implementation and checks](SUPPLIER_PRODUCT_ENDPOINTS.md). `POST /notify` remains log-and-acknowledge only, unchanged by request.

- [x] `POST /cancel-booking`: saved shared/private cancellation, ownership checks, single capacity release and repeat/redeemed/past responses. [Implementation and checks](BOOKING_CANCELLATION_ENDPOINT.md). The standard booking lifecycle now uses saved data.

- [x] `POST /book`: saved shared/private confirmations, frozen-price validation, stable tickets and atomic claim conversion. [Implementation and checks](BOOKING_ENDPOINT.md).

- [x] `POST /cancel-reservation`: atomic shared/private release, ownership validation, harmless retries, expiry and booking-race protection. [Implementation and checks](RESERVATION_CANCELLATION_ENDPOINT.md).

- [x] `POST /reserve`: atomic shared/private holds with frozen quotes, 60-minute expiry, persistent retries and concurrency protection. [Implementation and checks](RESERVATION_ENDPOINT.md).

- [x] `GET /get-availabilities`: saved option schedules, dated category/group prices, GYG balances and configured cutoff. [Implementation and checks](AVAILABILITY_ENDPOINT.md). Production source capacity uses the live HTTP seat feed; scheduled refresh and price preparation are implemented. Future event listeners remain separate work.

The admin baseline below was recorded on 2026-09-09; later delivery documents take precedence over its historical pending list.

## Available now

- [Option schedule configuration](OPTION_SCHEDULE_CONFIGURATION.md): inheritance, selected daily starts and inclusive date filters; other settings are preserved.

- [Saved-draft editing](DRAFT_EDITING.md): product content/media, adding options, option wording, unused-option removal and pickup-group splitting.

- Product details: click a saved product title or View product details after creation. See [details and next use cases](PRODUCT_DETAILS_AND_NEXT_USE_CASES.md).

- Saved product list: `/admin/getyourguide`, linked from admin navigation. Creation form: `/admin/getyourguide/create`. See [product list and read API](PRODUCT_LIST.md).
- Empty product creation, creation from one excursion, and creation from several excursions.
- Selective title, long-description and individual-media copying from one source. All translations of a selected field are retained with the existing `Translated<String>` object.
- Admin-authored multilingual product/option wording; empty drafts are valid.
- Explicit excursion/attendance combinations, with the authoritative pickup rule resolved by the backend. No automatic cross-product generation.
- Annotation-free draft factories, parent-owned options, creation audit, DDD repository persistence and original-response replay for concurrent retries.
- The neutral public catalog `ExcursionChannelSourceQueries` contract serves current draft source facts. Its implementation imports no GYG classes.
- Scheduled seat refresh and price preparation are implemented. The future event bridge is separate work.

## Admin command

`POST /api/admin/getyourguide/environments/{environment}/products`

Requires authenticated ADMIN, normal API CSRF protection, and an `Idempotency-Key` of 1–128 letters, numbers, dots, colons, underscores or hyphens. Supported environments: SANDBOX, CERTIFICATION, PRODUCTION. This endpoint only creates local drafts in the selected namespace.

Example request (illustrative IDs):

```json
{
  "mode": "FROM_EXCURSION",
  "sourceExcursionId": "10000000-0000-4000-8000-000000000001",
  "copy": { "title": true, "description": false, "mediaIds": [] },
  "content": { "title": null, "description": { "ENGLISH": "Our description", "GERMAN": "Unsere Beschreibung" } },
  "options": [
    {
      "excursionId": "10000000-0000-4000-8000-000000000001",
      "areaId": "20000000-0000-4000-8000-000000000001",
      "title": { "ENGLISH": "Cairo from Hurghada", "GERMAN": "Kairo ab Hurghada" },
      "description": {}
    }
  ]
}
```

- `EMPTY` has no source, copy selections or options.
- `FROM_EXCURSION` requires at least one selected option, all referencing the primary excursion.
- `FROM_EXCURSIONS` requires options from at least two distinct excursions, no primary source and no product-content copy selections.
- Include both boolean copy flags when supplying `copy`. Omitting the whole copy object selects nothing.
- Null text means no override: copy only if that field was selected. An empty translation map explicitly clears text. Own text overrides selected copied text.
- Pickup grouping is available during creation; see [grouping rules, story and payload](PICKUP_AREA_GROUPING.md). A null area with no pickup group selects the source meeting point. Pickup-required excursions cannot select meeting-point attendance. Pickup selection must resolve to a current source area/rule.
- Selected media IDs must belong to the primary source. This is reference copying, not upload or ownership transfer.
- Maximum 100 options and 100 distinct media references; title translations max 300 characters, description translations max 30,000.
- Response: HTTP 201 with the saved product, version and child options. Identical retries return the original creation result, even if source data later changes. Conflicting key reuse returns 409. The key is scoped by administrator and environment.
- Invalid sources/selections roll back both the product and command claim. Failures use the shared API problem shape with `issues`.

## Persistence and startup

Flyway `V27__gyg_admin_product_creation.sql` adds the command journal and converts earlier experimental scalar product/option text to English translation maps. It leaves already-translated values intact. Draft attendance extends the source mapping; older snapshots may still have no attendance.

The migration was exercised against isolated PostgreSQL test containers and is present in the running local database used for live browser verification. Draft editing reuses this schema and needs no additional migration.

## Original creation-delivery validation

Current draft-edit validation is recorded in [DRAFT_EDITING.md](DRAFT_EDITING.md); the results below describe the earlier creation delivery.

- Backend: 33 tests passed across draft creation/PostgreSQL integration, existing repository round trips, admin API boundaries, dependency direction and Modulith structure.
- Frontend: TypeScript check, changed-file ESLint and ten GYG tests passed.
- Browser: isolated Next.js instance and mock admin API used to inspect source selection, multilingual selective copying and draft creation. This does not substitute for a live database/deployment test.

Commands:

```text
mvn -q -Dtest=PickupGroupTest,GetYourGuideDependencyTest,ModularityTests,GygRepositoriesIntegrationTest,GygProductCreationIntegrationTest,GygProductAdminControllerTest test
npm run typecheck
npx vitest run --config vitest.getyourguide.config.ts
```

## Remaining deliveries

The availability continuation is implemented; see [the package review](AVAILABILITY_PLAN_REVIEW.md). Selling-price configuration, dated preparation, ticket categories, attendance, inventory, saved booking flows, readiness and local enable/disable/archive are implemented.

Cloud rollout, credentials/secrets, Scheduler activation and GetYourGuide portal certification remain operational steps. Reciprocal GYG commitments into the catalog seat ledger, private resource coordination in Production and the future event bridge are separate work. Inbound `/notify` remains log-and-acknowledge by request. Local lifecycle actions do not publish a listing in the Supplier Portal.

Multiple daily starting times belong within one option. The default shared seat limit applies across dates; date-specific exceptions are optional.

## Supplier API conformance review (2026-09-13)

The nine inbound endpoints were compared against GetYourGuide's published contract (OpenAPI v48 at integrator.getyourguide.com). Fixed in this delivery:

- `bookingReference` and `reservationReference` are `NJT-B-`/`NJT-R-` plus 12 symbols (contract cap: 25 characters).
- `retailPrice`/`currency` on `book` never fail the booking; they are recorded on the booking (`suppliedPrice`, flagged when they differ) in any ISO 4217 code.
- Booking retries replay by GYG booking reference and identical details, also after GetYourGuide re-reserved; reserve hands a consumed identical hold back for that purpose and ignores an omitted `gygActivityReference`.
- Availability degrades per departure: unprepared dates are absent, stale prepared rows are skipped, not-ready options answer an empty calendar; only unknown ids and bad ranges are errors.
- Product details carry `destinationLocation` (source city and alpha-3 country, configured fallback), cap wording at 512 characters and report groups per booking for GROUP options.
- Repeated GROUP items on `reserve` answer `INVALID_PARTICIPANTS_CONFIGURATION` with `groupConfiguration`; cancel-reservation uses `INVALID_RESERVATION` for consumed or mismatched holds; `addonItems` are ignored.

Still open: automatic preparation of the 365-day availability horizon needs a service credential for the source transport; availability-update notifications to GetYourGuide are not delivered; no ENABLED transition exists outside SANDBOX; `BOOKING_ALREADY_CANCELLED` keeps the spelling that passed certification while the OpenAPI enum says `BOOKING_ALREADY_CANCELED` (confirm with GetYourGuide support).
