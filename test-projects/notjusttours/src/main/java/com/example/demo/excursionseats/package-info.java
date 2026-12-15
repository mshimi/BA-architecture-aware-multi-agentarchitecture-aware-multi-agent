/**
 * The {@code excursionseats} module: the seat ledger for excursion departures — how many seats are already
 * sold for each {@code (excursionId, departureDate, timeSlot)}. The capacity counterpart the catalog's
 * commercials engine has always deferred to ("seats already sold are not subtracted here"): the catalog knows
 * the <em>supply</em> a schedule produces; this module knows the <em>demand</em> already holding it.
 *
 * <p>Purely event-fed: an {@code @ApplicationModuleListener} records one hold per trip on
 * {@link com.example.demo.fulfilment.TripEvent.TripBooked} (the trip id is the row's identity, so a
 * redelivered event is a harmless no-op) and releases it on
 * {@link com.example.demo.fulfilment.TripEvent.TripCancelled}. It never talks to fulfilment's tables or
 * internals — the event payload is the whole contract.
 *
 * <p>Exposes <strong>no API of its own</strong>: the read side is the catalog-owned
 * {@link com.example.demo.catalog.SoldSeatsProvider} SPI, implemented here. The direction is deliberately
 * inverted — this module listens to fulfilment, fulfilment depends on the catalog, so the catalog depending
 * on this module directly would close a module cycle. With the catalog owning the interface, this ledger stays
 * a pluggable downstream of both.
 *
 * <p>The transfer counterpart (sold seats per ride) is a separate, sibling module by design — different
 * addressing (route / vehicle / direction), different consumer (the transfers quoting), no shared model.
 */
package com.example.demo.excursionseats;
