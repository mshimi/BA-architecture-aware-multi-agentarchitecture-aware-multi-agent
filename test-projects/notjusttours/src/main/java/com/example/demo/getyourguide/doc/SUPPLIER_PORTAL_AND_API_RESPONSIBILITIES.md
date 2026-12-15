# GetYourGuide: Supplier Portal and API responsibilities

Checked: 2026-09-12. Scope: Supplier Integration API. The module recommendations below are proposed scope, not a claim that every feature is implemented or enabled.

## 1. What the admin enters in the Supplier Portal

| Setup | Supplier Portal responsibility |
| --- | --- |
| Customer-facing listing | Create the activity and maintain its title, description, photos, itinerary and meeting-point information. |
| Customer-facing options | Create the choices customers book, such as Cairo from Hurghada and Cairo from Safaga. Connect each option to its corresponding external product ID from our app. |
| Connection setup | Select our reservation system, map the option, and review pricing categories, capacity settings and prices before completing connection. |

GYG requires the activity to exist in the Supplier Portal before connecting it. Creating a local product in our app does **not** create or publish that listing. Local preparation can happen first. Sources: [listing editing](https://www.getyourguide.supply/articles/whats-new-for-suppliers-unlocked-spring-2026), [connection prerequisites](https://supply.getyourguide.support/hc/en-us/articles/14149999629853-Supported-Systems-Instructions), [option connection workflow](https://supply.getyourguide.support/hc/en-us/articles/18008029689373-Connecting-a-New-Product-to-Your-Reservation-System-Inbound-Connector).

## 2. What GYG needs from our API

The mandatory integration provides:

- **Availability:** return bookable dates, starting times and remaining capacity for the requested external product ID.
- **Reservation / reservation cancellation:** hold capacity temporarily and release the hold when cancelled.
- **Booking / booking cancellation:** confirm the reservation, return booking and ticket references, and process cancellations.
- **Availability update notifications:** proactively notify GYG about relevant capacity changes.

One external `productId` represents **one GYG option**, including all its starting times. Morning and afternoon departures do not need separate IDs. Source: [API overview and required components](https://integrator.getyourguide.com/documentation/overview).

## 3. Settings that can avoid double entry

| Setting | Ownership when the API feature is used | Otherwise |
| --- | --- | --- |
| Selling prices | Our app supplies retail prices through **Price over API**; select this pricing method in the portal. | Enter prices in the portal. |
| Ticket categories and age rules | **Pricing Categories over API** imports our configuration; review it in the portal. | Enter matching categories and rules in the portal. |
| Booking cutoff | Our API can supply `cutoffSeconds` for each departure. | Configure the portal cutoff. |

Pricing and category imports depend on supported/enabled features. Avoid independently editing imported category rules into conflicting values. Sources: [pricing choice](https://supply.getyourguide.support/hc/en-us/articles/17191931549469-Price-Page-for-Connected-Products), [category import](https://supply.getyourguide.support/hc/en-us/articles/18008074894493-Pricing-Categories-for-Connected-Products), [API fields](https://integrator.getyourguide.com/documentation/supplier_endpoints).

The API also offers **Product List** for connection selection and **Product Details** for basic title, description, destination and participant configuration. These can reuse existing data; they are not a complete listing creation/publishing API. Source: [supplier endpoints](https://integrator.getyourguide.com/documentation/supplier_endpoints).

## 4. Proposed scope for NotJustTours

- Keep local product grouping, excursion/transfer-area mappings, external IDs and connection state.
- Reuse catalog schedules, transfer rules and source prices. Keep GYG-specific selling-price policies and explicit overrides in GYG.
- Retain ticket-category mapping: GYG categories such as ADULT/CHILD/GROUP must resolve to the correct catalog rules and selling prices.
- Prefer Price over API and Pricing Categories over API to reduce repeated setup, subject to integration feature approval/enabling.
- Use existing translated content for local labels, copying assistance and Product Details. Do not build another full listing editor for photos, itinerary or portal-only settings just for connectivity.
- Next implementation priority: real availability, capacity holds, booking/cancellation and notifications. Source-change event listeners remain deferred as agreed.

This document proposes a boundary for future work; it does not authorize removing existing features.
