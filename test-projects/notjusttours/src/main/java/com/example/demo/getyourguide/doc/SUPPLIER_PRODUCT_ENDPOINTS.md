# Saved supplier product endpoints

- [x] All four endpoints implemented with saved data and locally checked on 2026-09-13.

These standard endpoints read GYG-owned option configuration:

| Endpoint | Saved data used |
|---|---|
| `GET /1/suppliers/{supplierId}/products` | Option supplier IDs and translated option/parent titles |
| `GET /1/products/{productId}` | Saved title/description and participant limits |
| `GET /1/products/{productId}/pricing-categories` | Ticket categories, ages, quantity/group bounds and current prepared reference prices |
| `GET /1/products/{productId}/addons` | Saved option validation; empty add-ons because this module does not sell add-ons |

`POST /1/notify` is unchanged: it still logs and acknowledges notifications without domain updates, as requested.

## Discovery and identity

`DiscoverSavedSupplierProducts` implements UC-10. Each returned API product is one saved option; the local parent activity UUID is not a supplier product ID. The supplier ID/name come from the existing GYG configuration. Unknown supplier IDs return `INVALID_SUPPLIER`.

Discovery uses the existing option identity index and owner snapshots through a read-only query port. Internal keyset pages are sorted by supplier option ID, with environment-bound continuation cursors. The web endpoint consumes all pages and returns the complete list, without an arbitrary first-page/product-count truncation. A repeatable-read transaction keeps the complete HTTP response consistent while edits happen concurrently.

Configured Sandbox drafts are discoverable for local onboarding. Outside Sandbox, parent and option must both be enabled. Disabled, archived, unnamed or incomplete options are excluded. Attendance, schedule, pricing, inventory binding and individual/group ticket configuration must be saved. Private options remain Sandbox-only because production private-resource coordination is not implemented. Remote option IDs are not required to discover an option for mapping.

Paused/sold-out inventory does not remove a configured option from discovery. Discovery describes onboarding configuration; it does not promise vacancies or fresh prices. Actual availability and reservation checks remain authoritative.

All four endpoints use the existing Basic authentication and server-selected environment. A distinct testing root resolves Sandbox. Query parameters cannot switch environments. A parent UUID, unknown ID, incomplete or ineligible option returns `INVALID_PRODUCT`, including when requesting add-ons. Certification fixture IDs have no special fallback, even if the legacy certification flag is enabled.

## Content and ticket rules

Use saved option wording first, with parent content as fallback when the option field is blank. Within each Translated value, prefer English, then a deterministic nonblank saved translation. The API receives one text string; all translations remain saved locally. The reader introduces no Java dependency on the language business module.

`destinationLocation` is required by the contract. It comes from the source excursion's city (English name) and its country as ISO 3166-1 alpha-3, captured on the option mapping at draft creation through the source transport (`ExcursionChannelSourceQueries.Source.destinationCity/destinationCountry`). Drafts created before that carry no destination and fall back to `app.getyourguide.destination.city`/`.country` (defaults Hurghada / EGY). Title and description are capped at 512 characters at a word boundary.

Individual details expose participants-per-booking limits. Group details expose groups-per-booking limits, which is what the contract defines for `participantsConfiguration` on group products; the group size lives in the pricing categories (`groupSizeMin`/`groupSizeMax`). Category responses preserve inclusive ages and saved quantity bounds, including null maxima. GROUP separates the group count from the group size.

A positive reference price maps to STANDARD and a retail price in currency minor units. A zero price maps to FREE_TICKET_REQUIRED with an empty price list: the current booking flow still issues a ticket and consumes the configured participant capacity. No unsaved FREE_NO_TICKET or NOT_PERMITTED category policy is invented.

## Reference prices and seasons

The pricing-categories endpoint has no requested travel date. `QuerySupplierReferencePrices` selects one earliest upcoming departure, within 400 days, with fresh prepared prices matching the current option revision and GYG settings version. It respects the saved schedule restrictions and requires a complete, untiered category set in one currency. It never combines categories from different dates or calculates source costs during a supplier GET.

Example: if the earliest prepared departure uses the October price, categories returns that reference. November availability continues to return its own November price. `/get-availabilities` and the frozen reservation quote remain authoritative for the actual travel date; the onboarding reference is not a fixed price for every season.

Missing/expired/revision-mismatched preparation returns `INTERNAL_SYSTEM_FAILURE` with a refresh explanation. It does not silently send zero, an old price, or certification pricing. Details/list/add-ons do not depend on fresh prices and remain readable. The admin must prepare an upcoming departure using the existing inventory refresh/private preparation actions.

## Add-ons and remaining work

Valid configured options return `{"data":{"addons":[]}}`. This is a supported empty catalogue, not implementation of add-on sales. The booking endpoint ignores `addonItems`.

No migrations, frontend changes, catalog calls or inventory writes are introduced. Domain objects remain annotation-free. Legacy test fixture classes and the separate private sandbox adapters are not the source for these standard endpoints. Real source capacity synchronization, remote availability delivery and the unchanged notify handler remain deferred.

## Verification

32 focused automated tests passed: saved discovery/seasonal-price PostgreSQL flows (6), private PostgreSQL regression/discovery (17), product wire contracts (6), certification fallback rejection (1), and module dependency boundaries (2).

Eight read-only local API scenarios passed against the running Docker-backed app: option-level list identity, saved wording, shared category/reference-price agreement, private group limits/price, empty add-ons, invalid/legacy IDs, authentication/environment isolation and stable repeated reads. Both saved shared options and all three private packages were verified. No booking or inventory data was changed.

Contract reference: [GetYourGuide supplier product/category/add-on endpoints](https://integrator.getyourguide.com/documentation/supplier_endpoints). Local checks do not constitute GetYourGuide production certification.
