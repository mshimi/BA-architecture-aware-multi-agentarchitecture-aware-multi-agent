package com.example.demo.catalog.internal.domain.commercials.offer;

import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.commercials.kernel.Priority;
import com.example.demo.catalog.internal.domain.commercials.kernel.StartTimes;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * A discount applied to an excursion within a departure / booking window — a standalone entity owning its own
 * id. An excursion may carry several offers; at quote time the one giving the lowest final price (that actually
 * lowers it) wins under the {@code APPLY_BEST} strategy.
 *
 * <p><strong>The supplier co-funds an offer.</strong> Offer amounts are supplier-NET figures: the saving is
 * taken off the NET (the supplier receives the reduced NET on an offer booking — see
 * {@code cart.ExcursionBreakdown#costTotal}) and the platform's markup percentage rides the reduced base, so
 * the margin rate stays constant. Decided 2026-08-04 (audit A4): launching an offer on a supplier's excursion
 * is a commercial agreement with that supplier, not a platform-funded promotion.
 *
 * <p>Both windows are fully closed (all bounds required); the start-time list is optional (empty = every slot).
 * Its only lifecycle transition is {@link #withdraw()} — a manual kill switch that is kept, not deleted. The
 * display {@link OfferState} is <em>derived</em> from the booking window vs today (or {@code DISABLED} once
 * withdrawn); only the {@code disabled} flag is persisted, so no scheduler is needed. Build via {@link #create}.
 */
@Entity
@Table(name = "excursion_offers")
@jakarta.persistence.EntityListeners(org.springframework.data.jpa.domain.support.AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Offer extends AbstractAggregateRoot<Offer> {

    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");

    @Id
    private UUID id;

    /**
     * Optimistic-lock guard (I1). The aggregate is saved by rewriting every part it holds, so an admin editing one
     * part writes back their stale copies of the parts they did not touch — silently reverting a colleague's
     * committed change. With a version the stale write fails instead. { Long} so rows written before the
     * column existed load as null.
     */
    @Version
    @Column(name = "version")
    private Long version;

    @Column(name = "excursion_id", nullable = false)
    private UUID excursionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false)
    private OfferKind kind;

    /** Percentage off — for PERCENTAGE_DISCOUNT / EARLY_BOOKING (0 otherwise). */
    @Column(name = "percent", nullable = false)
    private int percent;

    /** The fixed price / deduction — for FIXED_PRICE / MINUS_PRICE (null otherwise). */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "amount", column = @Column(name = "amount")),
        @AttributeOverride(name = "currency", column = @Column(name = "amount_currency", length = 3))
    })
    private Money amount;

    /** Minimum lead time in days — for EARLY_BOOKING (0 otherwise). */
    @Column(name = "days_before", nullable = false)
    private int daysBefore;

    @Column(name = "departure_from", nullable = false)
    private LocalDate departureFrom;

    @Column(name = "departure_till", nullable = false)
    private LocalDate departureTill;

    @Column(name = "booking_from", nullable = false)
    private LocalDate bookingFrom;

    @Column(name = "booking_till", nullable = false)
    private LocalDate bookingTill;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "start_times")
    private List<String> startTimes = new ArrayList<>();

    @Embedded
    @AttributeOverride(name = "value", column = @Column(name = "priority", nullable = false))
    private Priority priority;

    @Column(name = "disabled", nullable = false)
    private boolean disabled;

    /** Who created this row (JPA auditing, the finance pilot's convention); null = a system path. */
    @org.springframework.data.annotation.CreatedBy
    @jakarta.persistence.Column(name = "created_by", updatable = false)
    private java.util.UUID createdBy;

    /**
     * Who last wrote the row. These rows are immutable, so the only post-create write is the lifecycle flip —
     * making this the answer to "who retired it?" whenever the row is inactive/withdrawn.
     */
    @org.springframework.data.annotation.LastModifiedBy
    @jakarta.persistence.Column(name = "updated_by")
    private java.util.UUID updatedBy;


    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    private Offer(UUID id, UUID excursionId, OfferType type, ClosedDateWindow departure, ClosedDateWindow booking,
            StartTimes startTimes, Priority priority) {
        this.id = id;
        this.excursionId = excursionId;
        this.kind = type.kind();
        switch (type) {
            case OfferType.PercentageDiscount p -> this.percent = p.percent();
            case OfferType.FixedPrice f -> this.amount = f.price();
            case OfferType.MinusPrice m -> this.amount = m.amount();
            case OfferType.EarlyBooking e -> {
                this.percent = e.percent();
                this.daysBefore = e.daysBefore();
            }
        }
        this.departureFrom = departure.from();
        this.departureTill = departure.till();
        this.bookingFrom = booking.from();
        this.bookingTill = booking.till();
        this.startTimes = new ArrayList<>(startTimes.values());
        this.priority = priority;
        this.disabled = false;
        this.createdAt = Instant.now();
    }

    /**
     * Build a fresh offer (new id) owned by the given excursion, in its currency. Selects the offer type from
     * the kind, enforcing the per-kind invariants (percent 0–100, non-negative amount, days-before ≥ 1) and the
     * window invariants (every bound set; each window's end not before its start).
     */
    public static Offer create(UUID excursionId, OfferInput in, Currency currency) {
        if (excursionId == null) {
            throw new CommercialsException.InvalidOffer("an excursion id is required");
        }
        OfferType type = buildType(in, currency);
        ClosedDateWindow departure = new ClosedDateWindow(in.startFrom(), in.startTill());
        ClosedDateWindow booking = new ClosedDateWindow(in.bookingFrom(), in.bookingTill());
        StartTimes startTimes = StartTimes.reconstitute(canonicalSlots(in.startTimes()));
        return new Offer(UUID.randomUUID(), excursionId, type, departure, booking, startTimes, Priority.of(in.priority()));
    }

    // ── construction helpers ──────────────────────────────────────────────────────────────────────────

    private static OfferType buildType(OfferInput in, Currency currency) {
        return switch (in.kind()) {
            case PERCENTAGE_DISCOUNT -> new OfferType.PercentageDiscount(requirePercent(in.percent()));
            case FIXED_PRICE -> new OfferType.FixedPrice(parseAmount(in.amount(), currency));
            case MINUS_PRICE -> new OfferType.MinusPrice(parseAmount(in.amount(), currency));
            case EARLY_BOOKING -> {
                if (in.daysBefore() < 1) {
                    throw new CommercialsException.InvalidOffer("early-booking requires daysBefore >= 1");
                }
                yield new OfferType.EarlyBooking(requirePercent(in.percent()), in.daysBefore());
            }
        };
    }

    private static int requirePercent(int percent) {
        if (percent < 0 || percent > 100) {
            throw new CommercialsException.InvalidOffer("percent must be between 0 and 100");
        }
        return percent;
    }

    private static Money parseAmount(String amount, Currency currency) {
        if (amount == null || amount.isBlank()) {
            throw new CommercialsException.InvalidOffer("an amount is required");
        }
        BigDecimal value;
        try {
            value = new BigDecimal(amount.trim());
        } catch (NumberFormatException e) {
            throw new CommercialsException.InvalidOffer("invalid amount: " + amount);
        }
        if (value.signum() < 0) {
            throw new CommercialsException.InvalidOffer("an amount must not be negative");
        }
        return Money.of(value, currency);
    }

    private static List<String> canonicalSlots(List<String> startTimes) {
        TreeSet<LocalTime> parsed = new TreeSet<>();
        for (String raw : startTimes) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            try {
                parsed.add(LocalTime.parse(raw.trim(), HHMM));
            } catch (DateTimeParseException e) {
                throw new CommercialsException.InvalidOffer("invalid start time: " + raw);
            }
        }
        return parsed.stream().map(HHMM::format).toList();
    }

    // ── Behaviour ─────────────────────────────────────────────────────────────────────────────────────

    /** Rebuild the sealed offer type from the persisted columns. */
    public OfferType offerType() {
        return switch (kind) {
            case PERCENTAGE_DISCOUNT -> new OfferType.PercentageDiscount(percent);
            case FIXED_PRICE -> new OfferType.FixedPrice(amount);
            case MINUS_PRICE -> new OfferType.MinusPrice(amount);
            case EARLY_BOOKING -> new OfferType.EarlyBooking(percent, daysBefore);
        };
    }

    /** The final price this offer produces from the gross base. */
    public Money apply(Money base) {
        return offerType().apply(base);
    }

    /**
     * Whether the offer applies to a quote for a departure on {@code departureDate}, booked on
     * {@code bookingDate} at {@code startTime}: not withdrawn, both windows cover the dates, the start time
     * matches (when restricted), and — for early-booking — the booking is at least {@code daysBefore} days
     * before departure.
     */
    public boolean appliesFor(LocalDate departureDate, LocalDate bookingDate, String startTime) {
        if (disabled) {
            return false;
        }
        if (!departureWindow().covers(departureDate) || !bookingWindow().covers(bookingDate)) {
            return false;
        }
        if (!StartTimes.reconstitute(startTimes).matches(startTime)) {
            return false;
        }
        if (kind == OfferKind.EARLY_BOOKING) {
            return ChronoUnit.DAYS.between(bookingDate, departureDate) >= daysBefore;
        }
        return true;
    }

    /** The display state as of {@code today}: DISABLED if withdrawn, else SCHEDULED / ACTIVE / EXPIRED. */
    public OfferState state(LocalDate today) {
        if (disabled) {
            return OfferState.DISABLED;
        }
        ClosedDateWindow booking = bookingWindow();
        if (booking.startsAfter(today)) {
            return OfferState.SCHEDULED;
        }
        if (booking.endsBefore(today)) {
            return OfferState.EXPIRED;
        }
        return OfferState.ACTIVE;
    }

    /** Withdraw the offer (manual kill switch); kept, not deleted. No-op if already withdrawn. */
    public boolean withdraw() {
        if (disabled) {
            return false;
        }
        disabled = true;
        return true;
    }

    // ── Accessors ─────────────────────────────────────────────────────────────────────────────────────

    public UUID id() {
        return id;
    }

    public UUID excursionId() {
        return excursionId;
    }

    public OfferKind kind() {
        return kind;
    }

    public ClosedDateWindow departureWindow() {
        return new ClosedDateWindow(departureFrom, departureTill);
    }

    public ClosedDateWindow bookingWindow() {
        return new ClosedDateWindow(bookingFrom, bookingTill);
    }

    public List<String> startTimes() {
        return List.copyOf(startTimes);
    }

    public Priority priority() {
        return priority;
    }

    public boolean isDisabled() {
        return disabled;
    }

    public Instant createdAt() {
        return createdAt;
    }

    /** The admin who created this row (audited); null for system-created rows. */
    public java.util.UUID createdBy() {
        return createdBy;
    }

    /** The admin who last wrote the row — for these immutable rows, whoever flipped its lifecycle. */
    public java.util.UUID updatedBy() {
        return updatedBy;
    }

}
