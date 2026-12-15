package com.example.demo.excursionseats.internal.infrastructure;

import com.example.demo.catalog.SoldSeatsProvider;
import com.example.demo.excursionseats.internal.domain.SeatHold;
import com.example.demo.excursionseats.internal.domain.SeatHoldRepository;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * The ledger as the catalog sees it — this module's implementation of the catalog-owned
 * {@link SoldSeatsProvider} SPI (the catalog cannot depend on this module without closing a cycle through
 * fulfilment, so it owns the interface and we plug in). Straight over the ledger with no cache, deliberately:
 * the contract is that a sale a second ago shrinks the next calendar render, and the reads are index scans.
 *
 * <p>Held seats are trip holds PLUS active payment-window reservations (docs/features/seat-reservation.md):
 * a seat with an open payment session on it must vanish from every calendar and quote exactly like a sold
 * one, or the hard hold would only protect against the race it can see.
 */
@Component
class CatalogSoldSeatsAdapter implements SoldSeatsProvider {

    private final SeatHoldRepository holds;
    private final com.example.demo.excursionseats.internal.domain.SeatReservationRepository reservations;
    private final java.time.Clock clock;

    CatalogSoldSeatsAdapter(SeatHoldRepository holds,
            com.example.demo.excursionseats.internal.domain.SeatReservationRepository reservations,
            java.time.Clock clock) {
        this.holds = holds;
        this.reservations = reservations;
        this.clock = clock;
    }

    @Override
    public Map<LocalDate, Map<String, Integer>> seatsHeld(UUID excursionId, LocalDate from, LocalDate to) {
        Map<LocalDate, Map<String, Integer>> byDay = new HashMap<>();
        for (SeatHold hold : holds.findHeld(excursionId, from, to)) {
            byDay.computeIfAbsent(hold.departureDate(), day -> new HashMap<>())
                    .merge(hold.timeSlot(), hold.seats(), Integer::sum);
        }
        for (var reservation : reservations.findActive(excursionId, from, to, clock.instant())) {
            byDay.computeIfAbsent(reservation.departureDate(), day -> new HashMap<>())
                    .merge(reservation.timeSlot(), reservation.seats(), Integer::sum);
        }
        return byDay;
    }

    @Override
    public boolean hasStandingHolds(UUID excursionId) {
        // A pending payment binds a seat's meaning as much as a settled one — the type-change gate sees both.
        return holds.anyHeld(excursionId) || reservations.anyActive(excursionId, clock.instant());
    }
}
