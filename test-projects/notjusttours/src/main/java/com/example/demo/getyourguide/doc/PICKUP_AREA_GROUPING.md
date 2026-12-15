# Grouping pickup areas into an option

Implemented during product draft creation on 2026-09-08.

## Admin story

**As an admin, I want to combine pickup areas from one excursion into one GYG option, so customers can book a shared variation with one transfer price.**

Acceptance criteria:

- Select one area for a single pickup option, or 2–100 areas for a group.
- Every grouped area must currently belong to the selected excursion and resolve to the same pickup city. The excursion destination city is not used for this comparison.
- Pickup time windows may differ. They do not determine grouping eligibility; each area's original window is retained in the source snapshot for later operational use.
- **Require matching prices** accepts numerically equal amounts, including 50 and 50.00.
- **Use the highest selected price** explicitly permits differing transfer amounts. It still requires the same excursion, pickup city and currency.
- South EUR 50 and North EUR 70 therefore become one option with a EUR 70 transfer component under the highest-price policy.
- Unresolved areas/cities/prices, mixed currencies, duplicate members and overlapping selections for the same excursion are rejected.
- The form previews the amount; the backend independently resolves current source facts and validates on save.
- Review shows the selected areas, pricing policy and effective transfer component.
- Before saving, remove a group or split it into separate options. Splitting regenerates source-based translated titles per area and retains the group's description.
- Product and every child option save atomically. Failed validation saves neither the draft nor its retry claim.

## Product behavior

A grouped pickup is one child option with one excursion mapping. The annotation-free `PickupGroup` value object retains every area and stable transfer-rule ID, city, currency, source amount and pickup window. It also retains the explicit pricing policy and validated resulting amount.

The parent rejects duplicate attendance coverage within this draft creation command, including a grouped area also selected as a single-area option. Different excursions may reference the same area. This creation rule does not yet define future language/schedule variations.

The group remains compatible with several daily starting times within the option. Area grouping does not create a new departure or change catalog rules.

## Existing creation endpoint

Use the existing product POST command. A grouped option supplies:

```json
{
  "excursionId": "10000000-0000-4000-8000-000000000001",
  "areaId": null,
  "title": { "ENGLISH": "Marsa Alam — North and South pickup" },
  "description": {},
  "pickupGroup": {
    "areaIds": [
      "20000000-0000-4000-8000-000000000001",
      "20000000-0000-4000-8000-000000000002"
    ],
    "pricingPolicy": "HIGHEST_PRICE"
  }
}
```

`areaId` and `pickupGroup` are mutually exclusive. Both null selects meeting-point attendance. A group requires an explicit policy: `MATCHING_PRICE` or `HIGHEST_PRICE`. Clients send identities and policy, never authoritative prices.

The result has attendance kind `PICKUP_GROUP` and `pickupGroup` containing the validated member facts, `currency` and `transferAmount`.

## Persistence and boundaries

This is an additive snapshot change; no Flyway migration or schema reset is needed. Existing single-area snapshots omit the nullable group field and remain readable. Fingerprinting omits the absent group field so existing retry keys remain compatible. Product snapshots and command-replay snapshots are both covered by tests.

The neutral catalog source API now provides pickup city, cost currency, transfer amount and pickup window. GYG consumes it through its adapter. Catalog imports no GYG types and no source aggregates are changed.

## Pricing scope

The catalog field is a transfer **cost/surcharge**, not a complete GYG selling price. EUR 70 in this example is the group's transfer component. Source-derived retail pricing must later consume this group amount when building the option's selling price; Managed pricing must provide its final inclusive retail amount. Neither complete retail quoting nor live sales activation is implemented by this draft-creation change.

The snapshot is taken at creation. Source refresh, event listeners, regrouping already-saved options and full pricing/schedule configuration remain later deliveries.

## Verification

Both pricing policies allow differing pickup windows; PostgreSQL round-trip/replay tests verify that each area's window is preserved. Backend domain, PostgreSQL round-trip/replay, API decoding, dependency-direction and Modulith tests cover the grouped selection. Frontend helper tests cover equality, highest price, rule conflicts, splitting and source removal. A browser check with isolated source data covers the explicit EUR 50/EUR 70 choice and draft submission.

