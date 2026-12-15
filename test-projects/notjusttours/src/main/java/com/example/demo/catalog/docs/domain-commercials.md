# catalog — Domain Review: Commercials (pricing, schedule, offers, stop-sales)
_Reviewed 2026-07-25 at commit 1c656a4 (working tree) · 61 files reviewed · docs-only review, no code changed_
_Scope: `catalog/internal/domain/commercials/**` — root (19), `config` (5), `kernel` (2), `offer` (7), `pricing` (11), `schedule` (11), `stopsale` (6). Context only (not reviewed): `catalog/CommercialsEvent.java`, `catalog/BookingPricing.java`, the infrastructure assembler and the commercials use cases._

## What's already good

- **Value objects genuinely enforce their invariants at construction** — `pricing/DepartureWindow`, `offer/ClosedDateWindow`, `stopsale/Period`, `schedule/Pattern.weekly/explicitDates`, both `BookingWindow`s — and the price-rule type coherence is checked in *both* directions (`pricing/SharedPriceRule.java:45-47` rejects brackets, `pricing/PrivatePriceRule.java:49-51` rejects a per-person price), with bracket-overlap and open-upper-end ordering validated in `PrivatePriceRule.buildBrackets` (`pricing/PrivatePriceRule.java:78-108`).
- **Money discipline is solid at the primitive level**: `shared/domain/money/Money` normalises every amount to the currency's fraction digits (HALF_UP) at construction and guards same-currency arithmetic; the advertised per-person price is rounded **UP** so "per-person × pax" never undercuts the real total (`catalog/internal/domain/commercials/ExcursionCommercials.java:375-383`).
- **Clean role separation**: one aggregate implementing segregated `Quoting` (storefront read) and `CommercialsManagement` (admin write) interfaces, over the narrow read-only `CommercialExcursion` port — the commercials side structurally cannot mutate the excursion. The four first-class collaborators (`Pricing`, `Schedules`, `StopSales`, `Offers`) keep the 563-line `ExcursionCommercials` from being a god class: resolution logic lives with the collection that owns it.
- **Immutable-history lifecycle** is applied consistently across all four entity kinds (deactivate, never edit/delete), and `pricing/GroupBracket.java:21`'s `@JsonAlias("flatPrice")` keeps legacy JSON rows readable after the rename — a careful JSON-column migration touch.
- **This is the best-tested domain in the codebase**: 8 plain-JUnit classes / 65 tests under `src/test/java/com/example/demo/catalog/internal/domain/commercials/` cover rate-calendar, cheapest-rate, price-departure and booking-quote math without Spring (see CC-7 contrast below).

## Findings

### Logic & correctness

#### D1 [HIGH] `offerSaving` is computed against the pre-child-discount base but contractually subtracted from the child-discounted net ✅ Fixed 2026-07-26 · ⚠ re-fixed 2026-08-05

> **Follow-up 2026-08-05:** re-resolving against the party NET was itself wrong for the amount kinds.
> `FixedPrice.apply(base)` returns the fixed amount whatever the base — applied to a party net it
> collapsed the whole party to ONE seat's price (live scuba excursion, unit 45 NET / fixed 39: 2 adults
> were quoted total 39 NET, "saving" 51); `MINUS_PRICE` deducted once per booking instead of per fare;
> and a fixed price *above* the unit but below the party net (60 on a 50 unit × 2 adults) wrongly
> applied. `assemble` now resolves the offer against the per-adult UNIT — the same base the calendar's
> reference-party quote uses — takes the discounted unit, layers the child bands on it (a 50% band child
> pays 50% of the offer price, exactly how the calendar's `perPersonFinal` and the storefront compose
> it), and reports the summed party saving. Group rules keep resolving against the party flat (there the
> fixed price IS the group's price). Percentage offers are unchanged by construction (p% of every fare =
> p% of the party net), so the 2026-07-26 guarantee — saving ≤ net — still holds and both original
> regression tests still pass unmodified. New tests: per-person FIXED_PRICE/MINUS_PRICE multi-pax,
> above-unit fixed price never applies, group fixed price, child band on the offer price
> (`ExcursionCommercialsBookingQuoteTest`, `BookingQuoteUseCaseIntegrationTest`).

> **What landed (2026-07-26):** `bookingQuote` re-resolves the best offer against the assembled party NET, inside `assemble`, once the child bands have been applied — the figure the saving is contractually subtracted from. `resolveDeparturePricing` keeps resolving against the rule party base, which is what the party-less calendar view wants, and its Javadoc now says so instead of leaving the mismatch implicit.
>
> Chosen over "scale the saving by net/base": scaling is meaningless for a fixed-amount `MINUS_PRICE` offer, whereas re-resolving clamps it against the net naturally.
>
> Tests: 1 adult + 2 children in a 50% band at unit 100 (base 300, net 200) — a 20% offer now saves 40, not 60; a fixed 250 deduction, which sits between the net and the base, is clamped to the net. Both assert the load-bearing property that the saving can never exceed the net.
- **Where:** `catalog/internal/domain/commercials/ExcursionCommercials.java:442` and `453-455` (saving resolved against `rule.baseCost(party)`), vs `486-495` (`net` = adults × unit + discounted child fares); contract at `catalog/BookingPricing.java:42-44` ("offerSaving … subtracted from `net`") and `catalog/internal/domain/commercials/BookingQuote.java:46`.
- **Problem:** For a SHARED excursion, `resolveDeparturePricing` resolves the best offer against `base = pricePerPerson × pax` — every child priced as a full adult. `assemble` then builds `net` with child-band discounts applied, and the quote carries the *unreduced* saving next to the *reduced* net. A caller following the documented contract over-discounts: 1 adult + 2 children in a 50% band at unit 100 gives net = 200 but a 20% offer yields saving = 60 (20% of 300) — effectively 30% off; a 90% offer yields saving 270 > net 200, i.e. a negative total. `MINUS_PRICE` offers are clamped at the 300 base, not the 200 net, so the same overshoot applies.
- **Fix:** Resolve (or at least re-price) the offer against the assembled party net: move the `offers.bestOffer(...)` call from `resolveDeparturePricing` into `assemble` after `net` is known (percentage offers: apply to `net`; fixed offers: clamp at `net`), or scale the saving by `net/base`. Add a unit test with child bands + each offer kind.
- **Effort:** M

#### D2 [HIGH] Nothing enforces that active price rules match the excursion's (mutable) type — the documented deactivation cascade does not exist ✅ Fixed 2026-08-04
- **Where:** kind fixed at creation only: `catalog/internal/domain/commercials/pricing/PriceRule.java:116-132`; quoting branches on `excursion.type()` at `ExcursionCommercials.java:309/316` but on the *rule's* class at `ExcursionCommercials.java:447`; the promised cascade: `catalog/internal/domain/excursion/ExcursionType.java:6-7` ("an `ExcursionTypeChanged` event deactivates the excursion's price rules") — no listener in the codebase consumes `ExcursionEvent.ExcursionTypeChanged`.
- **Problem:** `ExcursionType` is admin-mutable (`Excursion.changeType` publishes the event). After SHARED → PRIVATE, the surviving active `SharedPriceRule`s keep winning quotes: the reference party becomes a `referencePax` group (line 309) yet is priced per head, and `bookingQuote` follows the `instanceof SharedPriceRule` branch — applying child bands to an excursion whose type says "children pay full pax". The inverse flip leaves bracket rules pricing a per-person product. Wrong money on a live sales path, triggered by an ordinary admin action.
- **Fix:** Defence in depth: (1) in `Pricing.resolveRule` (or `ExcursionCommercials`), skip rules whose concrete kind contradicts `excursion.type()`; (2) implement the missing listener (application layer — flagged for that review) so the rules actually deactivate.
- **Effort:** M

#### D3 [MED] `StopSales.covers` ignores lifecycle status — a lifted stop-sale still shuts departures inside the aggregate ✅ Fixed 2026-08-04
- **Where:** `catalog/internal/domain/commercials/StopSales.java:34-36` → `stopsale/StopSale.java:103-105` (no `isActive()` check). Contrast: `Pricing.resolveRule` checks `rule.isActive()` (`Pricing.java:53`), `Offers.bestOffer` checks `isDisabled()` (`Offers.java:51`), `Schedules` filters `active()` (`Schedules.java:36-38`).
- **Problem:** Correctness currently rests *entirely* on the infrastructure assembler loading only ACTIVE stop-sales. Within one aggregate instance, `removeStopSale(...)` (`ExcursionCommercials.java:155-159`) deactivates in memory but any subsequent quote on that instance still reports the departure as `STOP_SALE`; any future caller (or test) that assembles the aggregate with retired stop-sales — as the collaborator's own Javadoc ("active and retired", `StopSales.java:12`) invites — silently blocks sellable departures.
- **Fix:** `sales.stream().anyMatch(s -> s.isActive() && s.covers(date, slot))` in `StopSales.covers`.
- **Effort:** S

#### D4 [MED] Booking-window cutoff computed with a hard-coded UTC departure instant
- **Where:** `catalog/internal/domain/commercials/schedule/Schedule.java:195` — `slot.atDate(date).toInstant(java.time.ZoneOffset.UTC)`.
- **Problem:** The departure's local "HH:mm" is interpreted as UTC. For Egypt-based product (EET, UTC+2/+3) the real departure instant is 2–3 h *earlier* than the computed one, so `BookingWindow.allowsBooking` keeps departures bookable 2–3 h past the supplier's lead-hours cutoff (and shifts the horizon the same way). With `leadHours = 0` a customer can book a trip that already left.
- **Fix:** Introduce the excursion's (or platform's) zone: `slot.atDate(date).atZone(zone).toInstant()`; plumb the zone through `CommercialExcursion` or a fixed platform-zone constant until a per-excursion zone exists.
- **Effort:** M

#### D5 [MED] ~~`CapacityKind.POOLED` promises a shared daily pool but behaves identically to `PER_DEPARTURE`~~ ✅ Fixed 2026-09-06
- **Resolved** by the seat-reservation epic (`docs/features/seat-reservation.md`): `Schedules` splits supply by capacity kind and the quoting subtracts pooled supply against the whole day's holds (`SoldSeats.Window.heldOn`) — 6 sold at 09:00 really does leave 4 for 14:00. Mixed kinds on one slot are handled conservatively (under-advertised, never oversold). The 2026-09-05 interim create-reject is lifted.

#### D5-old (for the record)
- **Where:** promise: `catalog/internal/domain/commercials/schedule/CapacityKind.java:17-23` ("6 sold at 09:00 leaves only 4 for 14:00") and `schedule/Capacity.java:5-7` ("The booking context uses `kind()` to decide…"); reality: `Schedule.seatsFor` (`schedule/Schedule.java:191-200`) returns the full `seats` for every slot regardless of kind, `Schedules.bookableSeats` (`Schedules.java:63-72`) sums per `(date, slot)`, and `Schedule.capacity()` is never called outside the entity.
- **Problem:** A POOLED schedule with 3 slots and 10 seats advertises 10 seats *per slot* (30/day). Even granting that sold-seat subtraction is deferred to the fulfilment module (documented in `BookingQuotationException.NoAvailability`, `BookingQuotationException.java:93-97`), the domain exposes no pooled semantics at all for that module to build on — an oversell trap the moment seat usage lands, and a misleading admin choice today.
- **Fix:** Either implement pool-aware seat reporting (per-day remaining pool divided across slots) or mark POOLED as reserved/unsupported in `CapacityKind` and reject it in `Schedule.buildCapacity` until implemented.
- **Effort:** M (S for the reject-and-document option)

#### D6 [MED] A Private excursion whose smallest bracket floor exceeds `referencePax` yields an empty calendar and no "from" price
- **Where:** `catalog/internal/domain/commercials/ExcursionCommercials.java:245-249` (unpriceable reference party ⇒ slot omitted) with the reference party built at `306-317` from `config.referencePax()` (default 2, `config/CommercialConfig.java:34`); `pricing/PrivatePriceRule.java:57-63` returns empty when no bracket covers the size.
- **Problem:** Brackets legitimately start above 2 (e.g. 4–8 pax boat charter). With the default config, `resolveRule` can price nothing for the 2-pax reference party, so *every* departure disappears from `ratesForPeriod` and `cheapestRate` — the excursion looks sold out on the storefront although a 4-pax party quotes fine via `bookingQuote`. Nothing warns the admin; the only remedy is knowing to raise `referencePax`.
- **Fix:** In `referenceParty()`, clamp the reference size up to the smallest priceable bracket floor across active rules (or fall back to the cheapest bracket's `paxFrom` when the configured size is unpriceable).
- **Effort:** M

#### D7 [MED] Group-rate `*Final` components cannot reproduce non-floor totals under fixed-amount offers, and independent rounding can break the floor identity
- **Where:** `catalog/internal/domain/commercials/ExcursionCommercials.java:343-357` (components scaled by the floor factor via `scaleToFactor`, `366-373`); consumer guidance at `RateCalendar.java:107-118` ("so a caller reproduces any party's list total as `basePrice + pricePerPerson × pax`").
- **Problem:** Two money-math traps for the SPA rendering brackets: (1) for a `MINUS_PRICE` offer the factor is proportional at the floor only — bracket base 100 + 10/head, floor 2 pax, minus-30 offer gives `basePriceFinal` 75 / `pricePerPersonFinal` 7.50, so a 4-pax client-side total is 105 while the real quote is 110; (2) `basePriceFinal` and `pricePerPersonFinal` are each rounded HALF_UP independently, so even at the floor `basePriceFinal + pricePerPersonFinal × paxFrom` can drift a cent from `minPaxGroupPriceFinal`. The Javadoc documents the proportionality but still leaves the components as the only way to price non-floor sizes after an offer.
- **Fix:** Make the floor identity exact by deriving one component as the remainder (`basePriceFinal = minPaxGroupPriceFinal − pricePerPersonFinal × paxFrom`), and state explicitly in `RateCalendar.GroupRate` that `*Final` components are floor-only under fixed-amount offers (clients must re-quote for other sizes).
- **Effort:** S

#### D8 [LOW] `Period.covers` NPEs on a NULL `start_times` column while `PriceRule` defends against exactly that
- **Where:** `catalog/internal/domain/commercials/stopsale/Period.java:65` (`startTimes.matches(...)`, no null guard) vs `pricing/PriceRule.java:203-205` (`startTimeSet()` defaults a null) and `offer/Offer.java:228` (`StartTimes.reconstitute` is null-safe).
- **Problem:** Under `ddl-auto=update` (CC-4) a period row written before the JSON column existed — or inserted manually — reads back with `startTimes == null`, and every quote for that excursion then throws NPE. The sibling entities already treat a null JSON column as "all slots"; `Period` is the one asymmetric spot.
- **Fix:** `return (startTimes == null || startTimes.matches(HHMM.format(slot)));` inside the date-range check, or default in an accessor like `PriceRule.startTimeSet()`.
- **Effort:** S

### Organization

#### D9 [MED] All five domain repository ports are dead — and `StopSaleRepository`'s contract contradicts the entity it stores
- **Where:** `catalog/internal/domain/commercials/pricing/PriceRuleRepository.java:12`, `schedule/ScheduleRepository.java:12`, `stopsale/StopSaleRepository.java:12`, `offer/OfferRepository.java:12`, `config/CommercialConfigRepository.java:7` — no implementations, no callers (the infrastructure adapter injects its own package-private Spring Data repositories directly).
- **Problem:** The ports advertise a hexagonal seam that does not exist, and their Javadoc misleads: `StopSaleRepository.java:8-10` claims "a stop-sale has no lifecycle — it is **deleted** rather than deactivated" and declares `deleteById`, while `StopSale` carries a full ACTIVE/INACTIVE lifecycle (`stopsale/StopSaleStatus.java`), `ExcursionCommercials.removeStopSale` deactivates (`ExcursionCommercials.java:155-159`) and nothing ever deletes. `findByExcursionId` docs promising "all — active and retired" also contradict the assembler, which loads only active-and-current rows.
- **Fix:** Delete the five ports (the aggregate-level `ExcursionCommercialsRepository` is the real port), or have the JPA repositories implement them; either way rewrite the `StopSaleRepository` lifecycle claim.
- **Effort:** S

#### D10 [MED] Dead root-package types shadow live ones: `Departure`, `DepartureStatus`, `ChildBand`, plus two never-thrown exception subtypes
- **Where:** `catalog/internal/domain/commercials/Departure.java:11`, `DepartureStatus.java:4` (OPEN/CLOSED), `ChildBand.java:8` — zero usages in `src/main/java`; `CommercialsException.java:47-51` (`NoApplicablePrice`) and `54-58` (`InvalidCommercialConfig`, whose "e.g. a negative markup" example describes a field that moved to the `markup` module) are never thrown.
- **Problem:** `Departure`/`DepartureStatus` collide by simple name with the live `RateCalendar.Departure`/`RateCalendar.DepartureStatus` (AVAILABLE/STOP_SALE) in the *same package* — an IDE auto-import away from a wrong-type bug; `ChildBand`'s Javadoc references a "month-pricing calendar" that no longer exists. Dead members of a sealed exception hierarchy also force the web advice's `default ->` arm to cover them.
- **Fix:** Delete all five (and `StopSale.lastDate()`, `stopsale/StopSale.java:108-110`, unused in main code, while there).
- **Effort:** S

#### D11 [LOW] Every commercials entity extends `AbstractAggregateRoot` but none ever calls `registerEvent`
- **Where:** `pricing/PriceRule.java:55`, `schedule/Schedule.java:44`, `stopsale/StopSale.java:38`, `offer/Offer.java:48`, `config/CommercialConfig.java:31`. Events are instead published centrally by the write use case after save (`internal/application/usecases/commercial/CommercialsUseCase.java:61-65` publishes `CommercialsEvent.Changed`).
- **Problem:** The codebase convention is "aggregates extend `AbstractAggregateRoot` **and** publish via `registerEvent`". Here the superclass is inert plumbing that signals save-time domain events which never fire — a maintainer adding `registerEvent` to `Offer.withdraw()` would get double-publication semantics they didn't expect (Spring Data publishes on `save`, the use case publishes again). The centralized single coarse `Changed` event is itself a *good* choice (tiny payload, CC-4-safe) — the misleading inheritance is the issue.
- **Fix:** Drop `extends AbstractAggregateRoot<…>` from the five entities, or move the `Changed` publication into the entities via `registerEvent` and delete the use-case publication — one mechanism, not half of each.
- **Effort:** S

#### D12 [LOW] Kernel `StartTimes` throws the pricing-specific exception, so stop-sales mis-report and `Offer` duplicates the parser
- **Where:** `catalog/internal/domain/commercials/kernel/StartTimes.java:51` throws `CommercialsException.InvalidPriceRule`; `stopsale/Period.java:57` calls `StartTimes.of`, so a malformed stop-sale slot surfaces as **InvalidPriceRule** — contradicting `CommercialsException.java:74-75`, whose `InvalidStopSale` doc claims it covers "a malformed slot" (the web advice returns 400 either way, but the `code` field the SPA receives names the wrong entity); `offer/Offer.java:183-196` (`canonicalSlots`) re-implements trim/parse/dedupe/sort solely to throw `InvalidOffer` instead.
- **Fix:** Give `StartTimes.of` an exception-factory parameter (`Function<String, CommercialsException>`) or a kernel-neutral `InvalidStartTimes` exception; delete `Offer.canonicalSlots` and use the kernel VO in all three entities.
- **Effort:** S

### Readability

#### D13 [MED] The NET vs GROSS story is documented three contradictory ways around one `bestOffer` implementation
- **Where:** `offer/Offer.java:37-38` ("Offers reduce the customer GROSS price, never the supplier net"), `AppliedOffer.java:7-13` ("off the customer gross price"), `Offers.java:37-43` ("applied to the gross base"), `DeparturePricing.java:23` ("save off the gross") — versus `ExcursionCommercials.java:280` which subtracts the saving **from the supplier-NET base** to build `perPersonFinal`, `RateCalendar.java:18-21` ("Amounts are supplier NET … offer discount is reflected"), and the public contract `catalog/BookingPricing.java:42-44` ("offerSaving is the … discount in NET terms").
- **Problem:** The implemented semantics are consistent (savings are NET-denominated; the caller marks both up together) but half the Javadoc describes an older gross-side model. For money code, doc drift is a defect: the next maintainer "fixing" `bestOffer` to match `Offer.java:37` would double-discount.
- **Fix:** One sentence, stated identically in the four offer-side docs: "the saving is computed on and denominated in supplier NET; the markup layer scales it to gross".
- **Effort:** S

#### D14 [LOW] Stale scaffolding notes: the aggregate claims it "holds only the aggregate's attributes"
- **Where:** `ExcursionCommercials.java:49-50` ("For now this holds only the aggregate's attributes and their assembly; the read / command methods are added back incrementally") — the class contains the complete quoting and management behaviour; `CommercialsManagement.java:20` and `CommercialExcursion.java:20` carry the same "being built step by step" banner although every declared member is implemented and wired.
- **Fix:** Delete the three banners (CC-8 pattern).
- **Effort:** S

### Performance

#### D15 [MED] Hot quoting loops re-parse start-time strings on every membership check
- **Where:** `schedule/Schedule.java:164-166` — `departures()` runs `Departures.parse(startTimes)` (per-element `LocalTime.parse` + `TreeSet` + list copies) and is invoked by `produces` (`:178-180`), `seatsFor` (`:191-200`) and `Schedules.slotsOn` (`Schedules.java:48-56`); `offer/Offer.java:228` rebuilds `StartTimes.reconstitute(startTimes)` per `appliesFor` call.
- **Problem:** `ratesForPeriod` (`ExcursionCommercials.java:211-219`) drives O(days × slots × schedules) calls into `produces`/`seatsFor` and O(days × slots × offers [× brackets, via `groupRates`]) calls into `appliesFor` — a 365-day admin calendar for a 3-schedule, 4-slot excursion re-parses the same handful of "HH:mm" strings tens of thousands of times per request. Cheap fix, real allocation churn on the storefront's cached-aggregate hot path (the Caffeine cache shares one aggregate across requests, so per-call parsing is pure waste).
- **Fix:** Cache the parsed value in a `@jakarta.persistence.Transient` field (lazily initialised) on `Schedule` and `Offer`, mirroring how `PriceRule` already stores the `StartTimes` VO directly.
- **Effort:** S

#### D16 [LOW] `ratesForPeriod` accepts an unbounded date range
- **Where:** `ExcursionCommercials.java:200-219` — the only guard is `!from.isAfter(to)`; each day in `[from, to]` costs the full slot-resolution work above.
- **Problem:** The domain does per-day work proportional to the caller's range with no ceiling; a `from=today, to=+10y` request (web-layer clamping is outside this scope and not guaranteed) burns CPU inside the shared cached aggregate.
- **Fix:** Clamp the walked range in the aggregate (e.g. `to = min(to, from.plusDays(MAX_CALENDAR_DAYS))`, constant ~400) so the domain is safe regardless of caller.
- **Effort:** S

## Minor items (uncurated)

- `Party` accepts 0-pax parties and negative child ages; an empty party surfaces as `NotPriced` instead of an input error (`pricing/Party.java:16-31`).
- The reserved strategies are admin-selectable but silently fall back: `ConflictStrategy.NEWEST/PRIORITY/MOST_SPECIFIC` → cheapest-first (`Pricing.java:70-75`), `OfferStrategy.STACK` → apply-best (`Offers.java:43-47`); consider rejecting them in `CommercialConfig.update` until implemented.
- `Offer.priority` is persisted but never consulted — `Offers.bestOffer` breaks price ties by list order, contradicting `kernel/Priority.java:6-8`'s "highest priority wins the tiebreak" (contrast `Pricing.cheaper`, `Pricing.java:78-87`, which does use it).
- `Offer.state` derives only from the booking window — an offer whose departure window is fully past still displays ACTIVE (`offer/Offer.java:238-250`).
- `Schedules.lastAvailableDate` returns empty both for "open-ended" and "nothing upcoming"; `RateCalendar.java:39` documents `null` as "open-ended" only, so a fully-expired excursion reads as endlessly bookable (`Schedules.java:113-125`).
- `Priority`'s canonical constructor bypasses the `of()` defaulting, so `new Priority(-5)` is representable (`kernel/Priority.java:12-20`).
- `cheapestRate` materialises the whole window's calendar — including per-bracket offer resolution via `groupRates` — just to take a minimum (`ExcursionCommercials.java:292-298`).
- Two sibling `BookingWindow` classes (`pricing` dates vs `schedule` lead/horizon) are individually well-documented (`schedule/BookingWindow.java:12-15`) but easy to mis-import; a rename (`BookingDateRange` / `ReleaseWindow`) would remove the hazard.
- `ExcursionCommercials.config` could be `final` (`ExcursionCommercials.java:61`); `DeparturePricing`/`BookingQuote` sharing a "seats attributed to one `scheduleId` while `seats` sums *all* bookable schedules" shape (`ExcursionCommercials.java:257-263`, `DeparturePricing.java:17-18`) is documented but will need per-schedule attribution once seat usage lands.

## Cross-cutting items affecting this module

- **CC-1 (authorization):** ✅ **2026-07-26** — the stale claim is gone. `CommercialsUseCase.getOwnedBy` now exists (built on the `supplierId()` this layer already exposed, via a new `ExcursionCommercials.supplierId()`); the commands themselves are still keyed by excursion id, because every one of them is admin-only today. See application-commercial.md's CC-1 note.
- **CC-4 (schema management):** this domain is JSON-column heavy — `start_times` (jsonb) on `excursion_price_rules` (`pricing/PriceRule.java:80-82`), `excursion_offers` (`offer/Offer.java:90-92`), `excursion_schedules` (`schedule/Schedule.java:65-67`) and `excursion_stop_sale_periods` (`stopsale/Period.java:36-38`); `brackets` jsonb with nested `Money` on `excursion_price_rules` (`pricing/PrivatePriceRule.java:32-34`); `weekdays`/`explicit_dates` jsonb on the embedded `Pattern` (`schedule/Pattern.java:43-54`); single-table inheritance with `kind` discriminator (`pricing/PriceRule.java:52-53`); `@ElementCollection` table `excursion_stop_sale_periods` (`stopsale/StopSale.java:52-54`). All must stay in sync with the hand-maintained `db/create.sql`. Nullable-by-design `reference_pax`/`rate_window_days` with accessor-side defaulting (`config/CommercialConfig.java:52-65`) correctly dodges the primitive-NULL trap.
- **CC-7 (test shape):** positive outlier — `internal/domain/commercials` has 8 plain-JUnit test classes (65 `@Test`, zero `@SpringBootTest`) covering the quote math, plus dedicated JSON persistence tests (`PriceRulePersistenceTest`, `SchedulePatternPersistenceTest`, `StopSalePeriodsPersistenceTest`). Gaps: no unit test pins the child-band + offer interaction (D1) or the type-change mismatch (D2).
- **CC-8 (stale docs):** the "being built step by step / holds only attributes" banners (`ExcursionCommercials.java:49-50`, `CommercialsManagement.java:20`, `CommercialExcursion.java:20`), the gross-vs-NET drift (D13), `InvalidCommercialConfig`'s "negative markup" example (`CommercialsException.java:53`), and `ExcursionType.java:6-7`'s claim of a price-rule deactivation cascade that is not implemented. No `package-info.java` exists for `commercials` or any of its six sub-packages.
- **CC-9 (dead/unwired):** module-local instances — five unused repository ports (D9), dead `Departure`/`DepartureStatus`/`ChildBand` and two never-thrown exception subtypes (D10), inert `AbstractAggregateRoot` inheritance (D11), reserved-but-selectable strategies (`ConflictStrategy`, `OfferStrategy.STACK`), and unused `Offer.priority`/`StopSale.lastDate()`.

## Notes for the root summary

- The `ExcursionTypeChanged` deactivation cascade promised by `ExcursionType`'s Javadoc has no listener — the fix belongs to the catalog **application** layer (pairs with D2 here).
- The booking/cart modules consume `BookingPricing.Quote.offerSaving` under a contract that over-discounts child-band parties until D1 is fixed — coordinate the fix across the module boundary before relying on `net − offerSaving`.
- No timezone concept exists platform-wide; D4 (UTC departure instants) cannot be fixed cleanly until an excursion/platform zone is introduced (affects booking cutoffs and any future departure-time logic in other modules).
- `shared/domain/money/Money` lacks `multiply(int)` / `percentage(int)` / rounding-mode-aware `divide` — four call sites in this module hand-roll them (`ExcursionCommercials.java:366-383, 554-562`, `pricing/SharedPriceRule.java:58-59`, `pricing/GroupBracket.java:38`); a shared-kernel addition would centralise rounding policy.
