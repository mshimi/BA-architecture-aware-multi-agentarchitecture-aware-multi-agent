package com.example.demo.fulfilment.internal.queries.customer;

import com.example.demo.shared.annotations.Queries;
import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads a booking and derives its customer view inside one read-only transaction — the aggregate's children
 * (the trip and its pickup, the rides) are lazy, and open-in-view is off, so load and mapping must share the
 * session. Owner-scoped: a booking that is not the customer's maps to empty, indistinguishable from one that
 * does not exist. A kind with no customer surface yet maps to empty the same way.
 */
@Queries("fulfilmentCustomerBookingReader")
public class CustomerBookingReader {

    private final BookingRepository bookings;
    private final CustomerBookingMapper mapper;

    CustomerBookingReader(BookingRepository bookings, CustomerBookingMapper mapper) {
        this.bookings = bookings;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public Optional<BookingView> find(String reference, UUID customerId) {
        return bookings.findByReference(reference)
                .filter(booking -> booking.isOwnedBy(customerId))
                .map(mapper::toView);
    }

    /**
     * The customer's list, newest first, optionally narrowed to one customer-facing {@code status} — the
     * filter applies to the DERIVED status, so a masked no-show sits under {@code CONFIRMED} exactly as the
     * customer sees it. A kind with no card yet is skipped, never a 500.
     */
    @Transactional(readOnly = true)
    public List<BookingSummaryView> list(UUID customerId, BookingView.Status status) {
        return bookings.findByOwner(customerId).stream()
                .map(mapper::toSummary)
                .filter(Objects::nonNull)
                .filter(summary -> status == null || summary.status() == status)
                .toList();
    }
}
