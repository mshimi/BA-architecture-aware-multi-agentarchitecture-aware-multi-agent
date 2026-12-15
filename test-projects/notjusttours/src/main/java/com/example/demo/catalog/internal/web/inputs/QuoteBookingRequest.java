package com.example.demo.catalog.internal.web.inputs;

import com.example.demo.catalog.internal.domain.commercials.BookingRequest;
import com.example.demo.catalog.internal.domain.commercials.pricing.Party;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Body for pricing a single booking (the admin quoting {@code POST …/commercials/price}): the departure date, the
 * booking date (defaults to today when omitted), the chosen start time, the party make-up, and the requested
 * pickup area ({@code null} when none). Mapped to the domain {@link BookingRequest} by {@link #toBookingRequest()}.
 */
public record QuoteBookingRequest(
        @NotNull(message = "a departure date is required") LocalDate departureDate,
        LocalDate bookingDate,
        @NotBlank(message = "a start time is required") String startTime,
        @NotNull(message = "a party is required") @Valid PartyInput party,
        UUID pickupAreaId) {

    /**
     * The booking party: adults and each child's age ({@code childAges} is required — send {@code []} for none).
     * The group size that selects a Private excursion's bracket is the party head count (adults + children),
     * derived in the backend — it is not sent by the client.
     */
    public record PartyInput(
            @PositiveOrZero(message = "adults must not be negative") int adults,
            @NotNull(message = "childAges is required (use [] for none)") List<Integer> childAges) {
    }

    /** Map to the domain request, defaulting a missing booking date to {@code today} — the caller's clock's day. */
    public BookingRequest toBookingRequest(LocalDate today) {
        Party domainParty = new Party(party.adults(), party.childAges());
        return new BookingRequest(
                departureDate, bookingDate == null ? today : bookingDate, startTime, domainParty,
                pickupAreaId);
    }
}