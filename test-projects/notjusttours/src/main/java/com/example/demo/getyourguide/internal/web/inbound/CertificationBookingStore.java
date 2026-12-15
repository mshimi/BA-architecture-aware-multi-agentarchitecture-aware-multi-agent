package com.example.demo.getyourguide.internal.web.inbound;

import com.example.demo.getyourguide.internal.web.inbound.response.BookedResponse;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * The in-memory memory of the portal self-tests — with the domain layer removed, holds and bookings live only
 * here (owner decision 2026-09-07): a map of reservations, a map of bookings keyed by reservation (which is
 * what makes {@code book} idempotent per reservation, and a NEW reservation under a known
 * {@code gygBookingReference} a NEW booking — the change flow), and the bookings by their own reference for
 * {@code cancel-booking}. Nothing survives a restart, which is exactly right for test bookings; nothing is
 * ever a real NJT booking.
 */
@Component
class CertificationBookingStore {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final Map<String, Reservation> reservations = new ConcurrentHashMap<>();
    private final Map<String, BookedResponse> bookingsByReservation = new ConcurrentHashMap<>();
    private final Map<String, Booking> bookingsByReference = new ConcurrentHashMap<>();

    record Reservation(String reference, String productId, String gygBookingReference,
                       OffsetDateTime slot, OffsetDateTime expiresAt) {
    }

    static final class Booking {
        final String reservationReference;
        volatile boolean cancelled;

        Booking(String reservationReference) {
            this.reservationReference = reservationReference;
        }
    }

    Reservation hold(String productId, String gygBookingReference, OffsetDateTime slot, OffsetDateTime expiresAt) {
        var reservation = new Reservation(mint("NJT-R-"), productId, gygBookingReference, slot, expiresAt);
        reservations.put(reservation.reference(), reservation);
        return reservation;
    }

    Optional<Reservation> reservation(String reference) {
        return Optional.ofNullable(reservations.get(reference));
    }

    void releaseReservation(String reference) {
        reservations.remove(reference);
    }

    /** The booking already made for this reservation — the idempotent-retry answer of {@code book}. */
    Optional<BookedResponse> bookingFor(String reservationReference) {
        return Optional.ofNullable(bookingsByReservation.get(reservationReference));
    }

    void recordBooking(String reservationReference, BookedResponse booked) {
        bookingsByReservation.put(reservationReference, booked);
        bookingsByReference.put(booked.getBookingReference(), new Booking(reservationReference));
    }

    Optional<Booking> booking(String bookingReference) {
        return Optional.ofNullable(bookingsByReference.get(bookingReference));
    }

    static String mint(String prefix) {
        var suffix = new StringBuilder(12);
        for (int i = 0; i < 12; i++) {
            suffix.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return prefix + suffix;
    }
}
