package com.example.demo.transfers.internal.queries;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * The ONE booking-window rule — {@code pickupAt} needs at least {@code releaseHours} of lead from
 * {@code now} (hour-precise) and may lie at most {@code horizonDays} out. It lived as two private
 * copies in the search and quote handlers (transfers Q1), each reading its own server-local clock;
 * now both call here with {@code BusinessTime.now(clock, option.zone())} — the window opens and closes
 * on the wall time of the city the drive starts in, and a fixed-clock test can pin either edge.
 *
 * <p>Both arguments are therefore wall time in the SAME zone: {@code pickupAt} is what the customer chose
 * locally, and {@code now} is that same locality's clock. Passing a {@code now} from another zone silently
 * shifts every edge by the offset between them.
 */
final class BookingWindow {

    private BookingWindow() {
    }

    static boolean bookableAt(TransferOptionView option, LocalDateTime now, LocalDateTime pickupAt) {
        LocalDateTime earliest = now.plusHours(option.releaseHours());
        LocalDate latest = now.toLocalDate().plusDays(option.horizonDays());
        return !pickupAt.isBefore(earliest) && !pickupAt.toLocalDate().isAfter(latest);
    }
}
