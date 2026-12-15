package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.booking.*;
import com.example.demo.getyourguide.internal.domain.inventory.*;
import com.example.demo.getyourguide.internal.domain.product.ticketing.*;
import com.example.demo.getyourguide.internal.domain.reservation.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.shared.domain.Result;
import java.time.*;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * UC-14. Confirm a frozen GYG hold without repricing or taking capacity twice.
 * Pool -> reservation -> inventory locks serialize book with reserve, cancellation and expiry.
 * Tickets, booking, consumed reservation, confirmed claim and change entry commit together.
 *
 * <p>Retry model of the Supplier API: GetYourGuide retries a booking whose answer it never saw
 * every ten minutes, and re-reserves first once the hold has expired. A confirmed booking is
 * therefore replayed by its GYG booking reference and identical details even when the request
 * names a newer reservation; changed details are the booking-change flow and get a new booking.
 * The supplied retail price is recorded and flagged when it differs, never used to reject.
 */
@Service
@Primary
public class ConfirmOptionBooking implements ConfirmBookingUseCase {
    private static final Logger log = LoggerFactory.getLogger(ConfirmOptionBooking.class);
    private final GygReservationRepository reservations;
    private final GygBookingRepository bookings;
    private final GygInventoryPoolRepository pools;
    private final GygInventoryDayRepository days;
    private final SharedSeatClaimsUseCase claims;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public ConfirmOptionBooking(GygReservationRepository reservations, GygBookingRepository bookings,
            GygInventoryPoolRepository pools, GygInventoryDayRepository days, SharedSeatClaimsUseCase claims,
            Clock clock, PlatformTransactionManager manager) {
        this.reservations = reservations; this.bookings = bookings; this.pools = pools; this.days = days;
        this.claims = claims; this.clock = clock; this.transaction = new TransactionTemplate(manager);
    }

    private static class Rejected extends RuntimeException {
        final Failure failure;
        Rejected(Failure failure) { super(failure.message()); this.failure = failure; }
    }
    private static Rejected rejected(FailureKind kind, String message) { return new Rejected(new Failure(kind, message, List.of())); }
    private static void require(boolean valid, FailureKind kind, String message) { if (!valid) throw rejected(kind, message); }
    private static boolean text(String s, int max) { return s != null && !s.isBlank() && s.length() <= max; }
    private static boolean optionalText(String s, int max) { return s == null || s.length() <= max; }
    private static Instant instant(Departure d) { return OffsetDateTime.of(d.date(), d.startTime(), d.offset()).toInstant(); }

    public Result<BookingView, Failure> execute(Command command) {
        try {
            validate(command);
            return Result.success(transaction.execute(status -> confirm(command)));
        } catch (Rejected rejected) {
            return Result.failure(rejected.failure);
        }
    }

    private static void validate(Command c) {
        require(c != null && c.environment() != null && c.reservationReference() != null && text(c.reservationReference().value(), 200)
                && c.supplierProductId() != null && text(c.supplierProductId().value(), 255) && c.gygReferences() != null
                && text(c.gygReferences().bookingReference(), 200) && optionalText(c.gygReferences().activityReference(), 200),
                FailureKind.INVALID_INPUT, "Environment and reservation, option and GYG booking references are required");
        require(c.departure() != null && c.departure().date() != null && c.departure().startTime() != null && c.departure().offset() != null,
                FailureKind.INVALID_INPUT, "Exact offset-bearing departure required");
        require(c.participants() != null && !c.participants().lines().isEmpty() && c.participants().lines().size() <= 100,
                FailureKind.INVALID_INPUT, "Provide 1–100 booking items");
        for (var line : c.participants().lines()) require(line != null && line.category() != null && line.count() > 0
                && (line.category() == TicketCategory.GROUP ? line.groupSize() != null && line.groupSize() > 0 : line.groupSize() == null),
                FailureKind.INVALID_INPUT, "Each booking item needs a positive quantity; groupSize belongs only to GROUP");
        require(c.suppliedRetailPrice() != null, FailureKind.INVALID_INPUT, "Currency and retail prices are required");
        require(c.travelers() == null || c.travelers().size() <= 100, FailureKind.INVALID_INPUT, "At most 100 traveler records are supported");
        if (c.travelers() != null) for (var t : c.travelers()) require(t != null && optionalText(t.firstName(), 200)
                && optionalText(t.lastName(), 200) && optionalText(t.email(), 320) && optionalText(t.phoneNumber(), 80),
                FailureKind.INVALID_INPUT, "Invalid traveler details");
        if (c.pickup() != null && c.pickup().isPresent()) {
            var p = c.pickup().get();
            require(optionalText(p.hotelName(), 1000) && optionalText(p.address(), 2000)
                    && optionalText(p.notes(), 30000) && optionalText(p.requestedLanguage(), 32), FailureKind.INVALID_INPUT, "Invalid booking operational details");
        }
    }

    private BookingView confirm(Command c) {
        var initial = reservations.findByReference(c.environment(), c.reservationReference());
        if (initial.isEmpty()) {
            return replay(c).orElseThrow(() -> rejected(FailureKind.NOT_FOUND, "Unknown reservation in this environment"));
        }
        var id = day(initial.get().snapshot());
        require(id.environment() == c.environment(), FailureKind.INTERNAL_FAILURE, "Frozen inventory environment mismatch");
        pools.lock(c.environment(), id.poolId());
        var reservation = reservations.findByIdForUpdate(c.environment(), initial.get().snapshot().id())
                .orElseThrow(() -> rejected(FailureKind.INTERNAL_FAILURE, "Saved reservation unavailable"));
        var saved = reservation.snapshot();
        require(id.equals(day(saved)), FailureKind.INTERNAL_FAILURE, "Frozen inventory changed");
        require(saved.option().supplierProductId().equals(c.supplierProductId())
                && saved.gygReferences().bookingReference().equals(c.gygReferences().bookingReference())
                && (c.gygReferences().activityReference() == null || saved.gygReferences().activityReference() == null
                    || saved.gygReferences().activityReference().equals(c.gygReferences().activityReference())),
                FailureKind.REFERENCE_MISMATCH, "Option and GYG references must belong to the reservation");
        var ticketing = saved.option().configuration().ticketing();
        var allowed = ticketing instanceof TicketingPolicy.Individual i
                ? i.categories().stream().map(CategoryDefinition::category).toList() : List.of(TicketCategory.GROUP);
        for (var line : c.participants().lines()) if (!allowed.contains(line.category())) throw new Rejected(new Failure(
                FailureKind.INVALID_TICKET_CATEGORY, "Ticket category is not sold by the reserved option",
                List.of(new Issue("CATEGORY", "ticketCategory", line.category().name()))));
        require(instant(saved.departure().advertisedDeparture()).equals(instant(c.departure()))
                && Parties.canonical(saved.participants()).equals(Parties.canonical(c.participants())),
                FailureKind.REFERENCE_MISMATCH, "Departure and party must match the reservation; reserve amendments separately");
        var supplied = c.suppliedRetailPrice().differsFrom(saved.quote()) ? c.suppliedRetailPrice().deviating() : c.suppliedRetailPrice();
        if (supplied.deviates()) log.warn("GetYourGuide booking {} supplied {} {} (minor units) against the frozen quote {} {}; confirming and recording the deviation",
                c.gygReferences().bookingReference(), supplied.currency(), supplied.totalMinor(), saved.quote().currency(), saved.quote().total().amount());

        // Validate the commercial identity before replay; expiry/current settings never invalidate a committed booking.
        var previous = bookings.findByReservationId(c.environment(), saved.id());
        if (previous.isPresent()) {
            require(previous.get().snapshot().state() == BookingState.CONFIRMED, FailureKind.INVALID_STATE, "Booking was cancelled and cannot be confirmed again");
            return view(previous.get());
        }
        // A re-reservation made only to retry an already confirmed booking: replay it and let go of the redundant hold.
        var earlier = replay(c);
        if (earlier.isPresent()) {
            releaseRedundantHold(reservation, saved, id);
            return earlier.get();
        }
        require(saved.state() != ReservationState.CONSUMED, FailureKind.INTERNAL_FAILURE, "Consumed reservation has no booking");
        require(saved.state() == ReservationState.HELD && saved.expiresAt().isAfter(clock.instant()), FailureKind.RESERVATION_EXPIRED, "Reservation expired or was released; reserve again");
        var inventory = days.findByIdForUpdate(id).orElseThrow(() -> rejected(FailureKind.INTERNAL_FAILURE, "Held inventory is missing"));
        var claim = inventory.snapshot().claims().stream().filter(x -> x.id().equals(saved.inventoryClaimId())).findFirst()
                .orElseThrow(() -> rejected(FailureKind.INTERNAL_FAILURE, "Reservation claim is missing"));
        require(claim.reservationId().equals(saved.id()) && claim.bookingId() == null, FailureKind.INTERNAL_FAILURE, "Reservation claim ownership mismatch");
        require(claim.state() == ClaimState.HELD && claim.expiresAt().isAfter(clock.instant()), FailureKind.RESERVATION_EXPIRED, "Inventory hold is no longer active");
        long requiredUnits = saved.participants().lines().stream().mapToLong(ParticipantLine::count).sum();
        require(claim.units() == requiredUnits, FailureKind.INTERNAL_FAILURE, "Held quantity differs from the frozen party");
        var tickets = new ArrayList<Ticket>();
        for (var line : Parties.canonical(saved.participants()).lines()) for (int n = 0; n < line.count(); n++)
            tickets.add(new Ticket(line.category(), SupplierReferences.ticket(), TicketCodeType.QR_CODE, null));
        var booking = GygBooking.confirm(UUID.randomUUID(), new SupplierBookingReference(SupplierReferences.booking()), saved,
                c.travelers() == null ? List.of() : c.travelers(), c.pickup() == null ? null : c.pickup().orElse(null), tickets, clock.instant(), supplied);
        claims.confirm(id, saved.inventoryClaimId(), booking.snapshot().id());
        reservation.consume(clock.instant());
        reservations.save(reservation);
        return view(bookings.save(booking));
    }

    /** The confirmed booking for this GYG reference with identical option, departure and party, if one exists. */
    private Optional<BookingView> replay(Command c) {
        var party = Parties.canonical(c.participants());
        var history = bookings.findByGygBookingReference(c.environment(), c.gygReferences().bookingReference(), 101);
        require(history.size() < 101, FailureKind.INTERNAL_FAILURE, "Booking retry history requires review");
        for (var booking : history) {
            var s = booking.snapshot();
            if (s.state() != BookingState.CONFIRMED || !s.option().supplierProductId().equals(c.supplierProductId())
                    || !instant(s.departure().advertisedDeparture()).equals(instant(c.departure()))
                    || !Parties.canonical(s.participants()).equals(party)
                    || (c.gygReferences().activityReference() != null && s.gygReferences().activityReference() != null
                        && !s.gygReferences().activityReference().equals(c.gygReferences().activityReference()))) continue;
            return Optional.of(view(booking));
        }
        return Optional.empty();
    }

    private void releaseRedundantHold(GygReservation reservation, GygReservation.State saved, InventoryDayId id) {
        if (saved.state() != ReservationState.HELD) return;
        reservation.release(clock.instant());
        claims.release(id, saved.inventoryClaimId());
        reservations.save(reservation);
    }

    private static InventoryDayId day(GygReservation.State saved) {
        var bucket = saved.departure().inventoryBucket();
        if (bucket instanceof InventoryBucketReference.DayPool d) return d.inventoryDayId();
        if (bucket instanceof InventoryBucketReference.DepartureBucket d) return d.inventoryDayId();
        throw rejected(FailureKind.INTERNAL_FAILURE, "Frozen inventory bucket is missing");
    }

    private static BookingView view(GygBooking booking) {
        var s = booking.snapshot();
        return new BookingView(s.id(), booking.version(), s.environment(), s.reference(), s.reservationReference(), s.gygReferences(),
                s.option(), s.departure(), s.participants(), s.acceptedPrice(), s.travelers(), Optional.ofNullable(s.pickup()), s.tickets(),
                s.state(), s.confirmedAt(), Optional.ofNullable(s.cancelledAt()));
    }
}
