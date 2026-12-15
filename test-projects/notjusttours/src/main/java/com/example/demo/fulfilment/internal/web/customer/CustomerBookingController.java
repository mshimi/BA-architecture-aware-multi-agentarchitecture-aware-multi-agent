package com.example.demo.fulfilment.internal.web.customer;

import com.example.demo.fulfilment.internal.queries.customer.CustomerBookingReader;
import com.example.demo.fulfilment.internal.queries.customer.BookingSummaryView;
import com.example.demo.fulfilment.internal.queries.customer.BookingView;
import com.example.demo.security.CurrentCustomer;
import com.example.demo.security.UserRole;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * The customer reads their own booking — the {@link BookingView} contract, polymorphic on what was booked.
 * Under {@code /api/customer/**} so the global customer rule guards it, with the module's own
 * {@code fulfilment} segment (collision rule 4) until the old routes retire.
 *
 * <p>Owner-scoped: a booking that is not theirs answers 404 exactly like one that does not exist, so the
 * endpoint cannot be used to probe which references are real.
 */
@RestController("fulfilmentCustomerBookingController")
@RequestMapping("/api/customer/fulfilment/bookings")
class CustomerBookingController {

    private final CustomerBookingReader reader;

    CustomerBookingController(CustomerBookingReader reader) {
        this.reader = reader;
    }

    /**
     * The customer's bookings as list cards, newest first — optionally narrowed to one customer-facing
     * {@code status} (the derived one: a masked no-show sits under {@code CONFIRMED}).
     */
    @GetMapping
    List<BookingSummaryView> myBookings(@CurrentCustomer UserRole.CustomerRole customer,
            @RequestParam(required = false) BookingView.Status status) {
        return reader.list(customer.id(), status);
    }

    /** One of the customer's bookings, by the reference it is known under. */
    @GetMapping("/{reference}")
    BookingView myBooking(@CurrentCustomer UserRole.CustomerRole customer, @PathVariable String reference) {
        return reader.find(reference, customer.id())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No booking " + reference));
    }
}
