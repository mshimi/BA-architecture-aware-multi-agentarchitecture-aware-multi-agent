package com.example.demo.catalog;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

/**
 * The seat-ledger SPI the catalog's commercials engine subtracts sold seats through — implemented by the
 * {@code excursionseats} module (the direction is deliberately inverted: that module listens to fulfilment's
 * booking events, and fulfilment already depends on the catalog, so the catalog depending on the ledger
 * directly would close a module cycle; owning the interface here keeps the ledger a pluggable downstream).
 *
 * <p>When no implementation is on the classpath the catalog quotes against raw supply, exactly as before the
 * ledger existed — seat subtraction is an additive refinement, never a hard dependency.
 *
 * <p>Slots are the catalog's canonical {@code "HH:mm"} start-time labels — the same strings fulfilment
 * freezes on the trip at minting, so both sides address a departure identically.
 */
public interface SoldSeatsProvider {

    /**
     * Seats currently sold (held by standing trips) for every departure of {@code excursionId} in
     * {@code [from, to]} (inclusive), as {@code date → (timeSlot → seats)}. Days and slots with no holds are
     * absent; never {@code null}. Reads must be live — a sale a second ago shrinks the next calendar render.
     */
    Map<LocalDate, Map<String, Integer>> seatsHeld(UUID excursionId, LocalDate from, LocalDate to);

    /**
     * Whether ANY standing trip holds seats on {@code excursionId}, any departure, any date — the gate for
     * changes that would alter what a sold seat means (the SHARED ↔ PRIVATE type switch). Deliberately
     * date-blind: a hold in the past that still reads HELD is a trip that has not been settled, and its
     * seat's meaning matters until it is.
     */
    boolean hasStandingHolds(UUID excursionId);

    /**
     * An excursion's sold-seat counts moved — a hold was recorded or released. Published by the implementing
     * ledger; the catalog's live-projection listener recomputes the excursion's materialised card off it (its
     * from-price and sellable dates bake availability in, so a sale can flip a day sold-out or a cancellation
     * bring it back). Catalog-owned like the SPI itself, and for the same reason: the ledger may depend on the
     * catalog, never the other way around.
     */
    record Changed(UUID excursionId) {
    }
}
