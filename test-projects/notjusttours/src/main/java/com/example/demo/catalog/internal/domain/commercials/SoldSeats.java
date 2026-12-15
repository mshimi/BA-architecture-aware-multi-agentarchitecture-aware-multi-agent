package com.example.demo.catalog.internal.domain.commercials;

import java.time.LocalDate;

/**
 * The commercials aggregate's window onto seats already sold — what {@code bookableSeats} has always left out
 * ("supply only; seats already sold are not subtracted here"). A domain port so the aggregate stays pure: the
 * infrastructure adapter backs it with the {@code SoldSeatsProvider} SPI, and tests stub it.
 *
 * <p>Deliberately a two-step read — {@link #window} once per quote/calendar pass, then in-memory lookups per
 * departure — so a three-month calendar render costs one ledger query, not one per day. Implementations must
 * read <em>live</em> on every {@link #window} call: the assembled aggregate is cached and long-lived, and a
 * snapshot taken at assembly would advertise seats a booking claimed hours ago.
 */
public interface SoldSeats {

    /** An empty window — every departure reads as unsold. */
    Window EMPTY_WINDOW = new Window() {
        @Override
        public int held(LocalDate date, String timeSlot) {
            return 0;
        }

        @Override
        public int heldOn(LocalDate date) {
            return 0;
        }
    };

    /** No ledger — every departure reads as unsold. The default until a provider is plugged in. */
    SoldSeats NONE = (from, to) -> EMPTY_WINDOW;

    /** The sold-seat counts covering {@code [from, to]} (inclusive), fetched fresh. */
    Window window(LocalDate from, LocalDate to);

    /** One fetched range — in-memory lookups, no I/O. */
    interface Window {

        /** Seats sold for {@code (date, slot)} — {@code 0} when none. */
        int held(LocalDate date, String timeSlot);

        /**
         * Seats sold across EVERY slot of {@code date} — the day sum a {@code POOLED} schedule draws its
         * shared pool down by. {@code 0} when none.
         */
        int heldOn(LocalDate date);
    }
}
