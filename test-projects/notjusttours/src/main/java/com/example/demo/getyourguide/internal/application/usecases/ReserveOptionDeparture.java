package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.booking.*;
import com.example.demo.getyourguide.internal.domain.inventory.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.*;
import com.example.demo.getyourguide.internal.domain.product.ticketing.*;
import com.example.demo.getyourguide.internal.domain.reservation.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Money;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * UC-12. Persist a frozen price/option promise and a capacity claim in one transaction.
 * Lock order: canonical pool, owning product, then inventory/reservation rows. All source facts
 * are already prepared in GYG; a supplier request never calls an admin API or a source module.
 */
@Service
@Primary
public class ReserveOptionDeparture implements ReserveDepartureUseCase {
    private final GygProductRepository products;
    private final GygInventoryPoolRepository pools;
    private final GygInventoryDayRepository days;
    private final GygReservationRepository reservations;
    private final GygBookingRepository bookings;
    private final QueryOptionAvailability availability;
    private final SharedSeatClaimsUseCase claims;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public ReserveOptionDeparture(GygProductRepository products, GygInventoryPoolRepository pools,
            GygInventoryDayRepository days, GygReservationRepository reservations, GygBookingRepository bookings,
            QueryOptionAvailability availability, SharedSeatClaimsUseCase claims,
            Clock clock, PlatformTransactionManager manager) {
        this.products = products; this.pools = pools; this.days = days; this.reservations = reservations; this.bookings = bookings;
        this.availability = availability; this.claims = claims; this.clock = clock;
        this.transaction = new TransactionTemplate(manager);
    }

    private static class Rejected extends RuntimeException {
        final Failure failure;
        Rejected(Failure failure) { super(failure.message()); this.failure = failure; }
    }
    private static Rejected reject(FailureKind kind, String message) { return new Rejected(new Failure(kind, message, List.of())); }
    private static void require(boolean valid, FailureKind kind, String message) { if (!valid) throw reject(kind, message); }
    private static Instant instant(Departure d) { return OffsetDateTime.of(d.date(), d.startTime(), d.offset()).toInstant(); }

    /**
     * Active identical retries return their original promise without extending expiry. Expired or
     * released holds permit a new attempt; amendments have a different option, start or party.
     * An identical request whose hold was already booked hands back the consumed promise, because
     * GetYourGuide re-reserves before retrying a booking whose confirmation it never received.
     * Exceptions escape the transaction before becoming failures, so no partial hold can commit.
     */
    public Result<ReservationView, Failure> execute(Command command) {
        try {
            validate(command);
            return Result.success(transaction.execute(status -> reserve(command)));
        } catch (Rejected rejected) {
            return Result.failure(rejected.failure);
        }
    }

    private static void validate(Command c) {
        require(c != null && c.environment() != null && c.supplierProductId() != null && c.departure() != null
                && c.departure().date() != null && c.departure().startTime() != null && c.departure().offset() != null,
                FailureKind.INVALID_INPUT, "Environment, option and exact departure are required");
        require(c.gygReferences() != null && c.gygReferences().bookingReference() != null
                && !c.gygReferences().bookingReference().isBlank() && c.gygReferences().bookingReference().length() <= 200
                && (c.gygReferences().activityReference() == null || c.gygReferences().activityReference().length() <= 200),
                FailureKind.INVALID_INPUT, "A GYG booking reference of at most 200 characters is required");
        require(c.participants() != null && !c.participants().lines().isEmpty() && c.participants().lines().size() <= 100,
                FailureKind.INVALID_INPUT, "Provide 1–100 booking items");
        for (var line : c.participants().lines()) {
            require(line != null && line.category() != null, FailureKind.INVALID_INPUT, "Ticket category is required");
        }
    }

    /** A non-positive count is a participants problem: answer with the option's limits so the portal keeps correct bounds. */
    private static void requirePositiveCounts(GygOption.State option, ParticipantConfiguration party) {
        for (var line : party.lines()) {
            if (line.count() >= 1) continue;
            if (option.mapping().privatePackage() != null)
                throw participants(new QuantityRange(1, option.mapping().privatePackage().maximumParticipants()), 1, "Ticket count must be positive");
            if (option.configuration().ticketing() instanceof TicketingPolicy.Individual tickets)
                throw participants(tickets.participantsPerBooking(), null, "Ticket count must be positive");
            throw reject(FailureKind.NOT_READY, "Configure individual ticket categories or an explicit private package");
        }
    }

    /** The optional activity reference must agree when both sides carry it; a retry may omit it. */
    static boolean sameRemote(GygReferences saved, GygReferences requested) {
        return saved.bookingReference().equals(requested.bookingReference())
                && (saved.activityReference() == null || requested.activityReference() == null
                    || saved.activityReference().equals(requested.activityReference()));
    }

    private ReservationView reserve(Command c) {
        var initial = products.findBySupplierProductId(c.environment(), c.supplierProductId())
                .orElseThrow(() -> reject(FailureKind.NOT_FOUND, "Unknown option supplier product ID"));
        var initialOption = option(initial, c.supplierProductId());
        require(initialOption.configuration() != null && initialOption.configuration().inventory() != null,
                FailureKind.NOT_READY, "Configure option inventory first");
        UUID poolId = initialOption.configuration().inventory().poolId();
        pools.lock(c.environment(), poolId);
        var owner = products.findByIdForUpdate(c.environment(), initial.snapshot().id())
                .orElseThrow(() -> reject(FailureKind.NOT_FOUND, "Unknown option"));
        var option = option(owner, c.supplierProductId());
        require(option.configuration() != null && option.configuration().inventory() != null
                && poolId.equals(option.configuration().inventory().poolId()),
                FailureKind.VERSION_CONFLICT, "Option inventory changed; retry the request");

        requirePositiveCounts(option, c.participants());
        var party = Parties.canonical(c.participants());
        var history = reservations.findByGygBookingReference(c.environment(), c.gygReferences().bookingReference(), 101);
        require(history.size() < 101, FailureKind.INTERNAL_FAILURE, "Reservation retry history requires review");
        for (var previous : history) {
            var saved = previous.snapshot();
            if (!saved.option().supplierProductId().equals(c.supplierProductId())
                    || !instant(saved.departure().advertisedDeparture()).equals(instant(c.departure()))
                    || !Parties.canonical(saved.participants()).equals(party)
                    || !sameRemote(saved.gygReferences(), c.gygReferences())) continue;
            if (saved.state() == ReservationState.HELD && saved.expiresAt().isAfter(clock.instant())) return view(previous);
            if (saved.state() == ReservationState.CONSUMED) {
                var booking = bookings.findByReservationId(c.environment(), saved.id());
                require(booking.isPresent(), FailureKind.INTERNAL_FAILURE, "Consumed reservation has no booking");
                if (booking.get().snapshot().state() == BookingState.CONFIRMED) return view(previous);
            }
        }

        int units = units(option, party);
        var start = instant(c.departure()).atOffset(ZoneOffset.UTC);
        var queried = availability.execute(new QueryAvailabilityUseCase.Query(c.environment(), c.supplierProductId(), start, start))
                .fold(value -> value, failure -> { throw new Rejected(failure); });
        var occurrence = queried.occurrences().stream().findFirst()
                .orElseThrow(() -> reject(FailureKind.UNSUPPORTED_DEPARTURE, "No prepared departure matches the requested time"));
        require(occurrence.sellable() && occurrence.vacancies().orElse(0) >= units,
                FailureKind.INSUFFICIENT_CAPACITY, "Not enough available capacity for this departure and party");
        var departure = occurrence.departure();
        var dayId = new InventoryDayId(c.environment(), poolId, departure.date());
        var day = days.findByIdForUpdate(dayId).orElseThrow(() -> reject(FailureKind.SOURCE_UNAVAILABLE, "Inventory day is missing"));
        require(day.snapshot().source() != null, FailureKind.SOURCE_UNAVAILABLE, "Source capacity is missing");
        var bucket = day.snapshot().source().scope() == SourceSeatSnapshot.Scope.DAY_POOL
                ? (InventoryBucketReference) new InventoryBucketReference.DayPool(dayId)
                : new InventoryBucketReference.DepartureBucket(dayId, departure.startTime());
        var selected = new SelectedDeparture(departure, new SourceDepartureReference(option.mapping().excursionId(), departure), bucket);
        var quote = quote(party, occurrence);
        Instant now = clock.instant(), expiry = now.plus(Duration.ofMinutes(60));
        UUID id = UUID.randomUUID();
        UUID claim = claims.hold(dayId, id, departure.startTime(), units, expiry);
        var held = GygReservation.hold(id, c.environment(), new SupplierReservationReference(SupplierReferences.reservation()),
                c.gygReferences(), new OptionSnapshot(owner.snapshot().id(), option.id(), option.supplierProductId(),
                option.configurationRevision(), option.mapping(), option.configuration()), selected, party, quote, claim, now, expiry);
        return view(reservations.save(held));
    }

    private static GygOption.State option(GygProduct product, SupplierProductId id) {
        return product.snapshot().options().stream().filter(o -> o.supplierProductId().equals(id)).findFirst()
                .orElseThrow(() -> reject(FailureKind.NOT_FOUND, "Unknown option"));
    }
    private static boolean within(long count, QuantityRange range) {
        return count >= range.minimum() && (range.maximum() == null || count <= range.maximum());
    }
    private static Rejected category(TicketCategory category) {
        return new Rejected(new Failure(FailureKind.INVALID_TICKET_CATEGORY, "This option does not sell " + category,
                List.of(new Issue("CATEGORY", "ticketCategory", category.name()))));
    }
    private static Rejected participants(QuantityRange range, Integer groups, String message) {
        var bounds = new ArrayList<Issue>();
        bounds.add(new Issue("BOUND", "participants.minimum", String.valueOf(range.minimum())));
        bounds.add(new Issue("BOUND", "participants.maximum", String.valueOf(range.maximum())));
        if (groups != null) bounds.add(new Issue("BOUND", "groups.maximum", String.valueOf(groups)));
        return new Rejected(new Failure(FailureKind.INVALID_PARTICIPANTS_CONFIGURATION, message, bounds));
    }
    /** Seats consumed by a canonical party. A private package is one resource: exactly one group per booking. */
    private static int units(GygOption.State option, ParticipantConfiguration party) {
        if (option.mapping().privatePackage() != null) {
            int max = option.mapping().privatePackage().maximumParticipants();
            for (var line : party.lines()) if (line.category() != TicketCategory.GROUP) throw category(line.category());
            for (var line : party.lines()) if (line.groupSize() == null || line.groupSize() < 1 || line.groupSize() > max)
                throw participants(new QuantityRange(1, max), 1, "Each private group needs 1–" + max + " participants");
            int groups = party.lines().stream().mapToInt(ParticipantLine::count).sum();
            if (groups != 1) throw participants(new QuantityRange(1, max), 1, "This private package hosts one group per booking");
            return 1;
        }
        require(option.configuration().ticketing() instanceof TicketingPolicy.Individual,
                FailureKind.NOT_READY, "Configure individual ticket categories or an explicit private package");
        var tickets = (TicketingPolicy.Individual) option.configuration().ticketing();
        long total = 0;
        for (var line : party.lines()) {
            var category = tickets.categories().stream().filter(d -> d.category() == line.category()).findFirst()
                    .orElseThrow(() -> category(line.category()));
            if (line.groupSize() != null || line.count() < 1 || !within(line.count(), category.ticketsPerBooking()))
                throw participants(tickets.participantsPerBooking(), null, "Invalid quantity for " + line.category());
            total += line.count();
        }
        for (var category : tickets.categories()) {
            int count = party.lines().stream().filter(p -> p.category() == category.category()).mapToInt(ParticipantLine::count).sum();
            if (!within(count, category.ticketsPerBooking()))
                throw participants(tickets.participantsPerBooking(), null, "Required category quantity is missing: " + category.category());
        }
        if (total > Integer.MAX_VALUE || !within(total, tickets.participantsPerBooking()))
            throw participants(tickets.participantsPerBooking(), null, "Party size is outside the option limits");
        return (int) total;
    }
    private RetailQuote quote(ParticipantConfiguration party, OccurrenceView occurrence) {
        List<PricedParticipantLine> lines = new ArrayList<>();
        require(!occurrence.retailPrices().isEmpty(), FailureKind.PRICE_UNAVAILABLE, "Prepared prices are missing");
        var currency = occurrence.retailPrices().getFirst().unitPrice().currency();
        Money total = Money.zero(currency);
        for (var person : party.lines()) {
            var price = occurrence.retailPrices().stream().filter(p -> p.category() == person.category()).findFirst()
                    .orElseThrow(() -> reject(FailureKind.PRICE_UNAVAILABLE, "Prepared category price is missing"));
            var lineTotal = price.unitPrice().multiply(person.count());
            lines.add(new PricedParticipantLine(person.category(), person.count(), person.groupSize(), price.unitPrice(), lineTotal));
            total = total.add(lineTotal);
        }
        return new RetailQuote(currency, lines, total, clock.instant());
    }
    private static ReservationView view(GygReservation reservation) {
        var s = reservation.snapshot();
        return new ReservationView(s.id(), reservation.version(), s.environment(), s.reference(), s.gygReferences(), s.option(),
                s.departure(), s.participants(), s.quote(), s.state(), s.createdAt(), s.expiresAt());
    }
}
