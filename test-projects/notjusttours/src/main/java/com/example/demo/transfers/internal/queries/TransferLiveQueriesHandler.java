package com.example.demo.transfers.internal.queries;

import com.example.demo.shared.annotations.Queries;
import com.example.demo.transfers.internal.domain.live.TransferLiveState;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Read-side handler implementing {@link TransferLiveQueries}. Reads the route/pax matches (cheapest-first) from
 * {@link TransferLiveSearchRepository}, then keeps only the options bookable for the requested pickup instant —
 * each option's own booking window: at least {@code releaseHours} of lead (checked to the hour against the pickup
 * time, not rounded to whole days) and no further ahead than {@code horizonDays}. The window is per-row, so it is
 * applied here rather than in SQL.
 */
@Queries
class TransferLiveQueriesHandler implements TransferLiveQueries {

    private final TransferLiveSearchRepository options;
    private final java.time.Clock clock;

    TransferLiveQueriesHandler(TransferLiveSearchRepository options, java.time.Clock clock) {
        this.clock = clock;
        this.options = options;
    }

    @Override
    public List<TransferOptionView> search(UUID startArea, UUID targetArea, int pax, LocalDateTime pickupAt) {
        List<TransferOptionView> matches =
                options.search(startArea, targetArea, Math.max(1, pax), TransferLiveState.LIVE);
        if (pickupAt == null) {
            return matches;
        }
        // "Now" is read per option, in that option's own zone: pickupAt is wall time where the drive starts, so
        // a Cairo clock would open and close the window at the wrong moment for anything running elsewhere.
        return matches.stream()
                .filter(option -> BookingWindow.bookableAt(option,
                        com.example.demo.shared.domain.time.BusinessTime.now(clock, option.zone()), pickupAt))
                .toList();
    }
}
