package com.example.demo.catalog.internal.domain.commercials;

import com.example.demo.catalog.internal.domain.commercials.pricing.Party;
import java.time.LocalDate;
import java.util.UUID;

/**
 * What to price for a single booking: the departure date, the booking date (checked against the booking window),
 * the chosen start time, the party make-up, and the requested pickup area (its transfer rule is resolved into the
 * quote). {@code pickupAreaId} is {@code null} when no transfer is chosen or the excursion offers none. Priced by
 * the booking-quote assembler into a {@link BookingQuote} (the commercials aggregate resolves the pricing via
 * {@link Quoting#priceDeparture(BookingRequest)}; the assembler layers the excursion policies on top).
 */
public record BookingRequest(
        LocalDate departureDate, LocalDate bookingDate, String startTime, Party party, UUID pickupAreaId) {}
