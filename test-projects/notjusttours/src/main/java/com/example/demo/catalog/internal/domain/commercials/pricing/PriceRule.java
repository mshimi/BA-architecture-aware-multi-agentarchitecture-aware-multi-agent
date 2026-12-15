package com.example.demo.catalog.internal.domain.commercials.pricing;

import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.commercials.kernel.Priority;
import com.example.demo.catalog.internal.domain.commercials.kernel.StartTimes;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorColumn;
import jakarta.persistence.DiscriminatorType;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Defines the cost structure for an excursion within a departure / booking / time-slot window — a standalone
 * entity owning its own id. An excursion may carry several rules; at quote time the highest-priority active one
 * that both matches and can price the party wins.
 *
 * <p><strong>Abstract base of a type-specific hierarchy.</strong> The concrete rule is chosen from the excursion's
 * {@link ExcursionType}: {@link SharedPriceRule} (per-person) for Shared, {@link PrivatePriceRule} (group brackets)
 * for Private. This base owns the common state (windows, start times, priority, lifecycle) and the
 * {@link #baseCost(Party)} contract each subclass implements; the pricing shape lives entirely on the subclass.
 * Persisted as a single table ({@code excursion_price_rules}) with a {@code kind} discriminator.
 *
 * <p>A rule's content is immutable — it is never edited. Its only lifecycle transition is {@link #deactivate()}:
 * editing a price means adding a new rule and deactivating the old, which is kept. Deactivated rules are retained
 * with their timestamps, so the rules themselves are the price history. Amounts are the supplier NET price
 * (platform markup is applied at quote time). Build one via {@link #create}.
 */
@Entity
@Table(name = "excursion_price_rules")
@Inheritance(strategy = InheritanceType.SINGLE_TABLE)
@DiscriminatorColumn(name = "kind", discriminatorType = DiscriminatorType.STRING)
@jakarta.persistence.EntityListeners(org.springframework.data.jpa.domain.support.AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public abstract class PriceRule extends AbstractAggregateRoot<PriceRule> {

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

    /** The departure-date window (required start, optional open end); its columns are declared here. */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "from", column = @Column(name = "departure_from", nullable = false)),
        @AttributeOverride(name = "till", column = @Column(name = "departure_till"))
    })
    private DepartureWindow departure;

    /** The (optional) booking-date window; reads back {@code null} when both bounds are absent (unbounded). */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "from", column = @Column(name = "booking_from")),
        @AttributeOverride(name = "till", column = @Column(name = "booking_till"))
    })
    private BookingWindow booking;

    /** The departure time slots this rule applies to (empty = every slot), stored as a JSON array of "HH:mm". */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "start_times")
    private StartTimes startTimes;

    @Embedded
    @AttributeOverride(name = "value", column = @Column(name = "priority", nullable = false))
    private Priority priority;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private PriceRuleStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "deactivated_at")
    private Instant deactivatedAt;

    /** Who created this rule (JPA auditing, the finance pilot's convention); null = a system path. */
    @org.springframework.data.annotation.CreatedBy
    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    /**
     * Who last wrote the row. Rules are immutable, so the only post-create write is {@link #deactivate()} —
     * making this, whenever {@link #deactivatedAt} is set, the answer to "who retired this price?".
     */
    @org.springframework.data.annotation.LastModifiedBy
    @Column(name = "updated_by")
    private UUID updatedBy;

    /** Assemble the common state for a fresh, active rule; called by each subclass constructor. */
    protected PriceRule(UUID id, UUID excursionId, DepartureWindow departure, BookingWindow booking,
            StartTimes startTimes, Priority priority) {
        this.id = id;
        this.excursionId = excursionId;
        this.departure = departure;
        this.booking = booking;
        this.startTimes = startTimes;
        this.priority = priority;
        this.status = PriceRuleStatus.ACTIVE;
        this.createdAt = Instant.now();
    }

    /**
     * Build a fresh, active rule (new id) owned by the given excursion, of the concrete kind its
     * {@link ExcursionType} selects (per-person for Shared, group brackets for Private). Each attribute is built
     * as a value object enforcing its own invariants.
     */
    public static PriceRule create(UUID excursionId, ExcursionType type, Currency currency, PriceRuleInput in) {
        if (excursionId == null) {
            throw new CommercialsException.InvalidPriceRule("an excursion id is required");
        }
        UUID id = UUID.randomUUID();
        DepartureWindow departure = new DepartureWindow(in.startFrom(), in.startTill());
        BookingWindow booking = new BookingWindow(in.bookingFrom(), in.bookingTill());
        StartTimes times = StartTimes.of(in.startTimes());
        Priority priority = Priority.of(in.priority());
        if (type.pricedPerPerson()) {
            return SharedPriceRule.create(id, excursionId, departure, booking, times, priority, currency, in);
        }
        if (type.usesGroupBrackets()) {
            return PrivatePriceRule.create(id, excursionId, departure, booking, times, priority, currency, in);
        }
        throw new CommercialsException.InvalidPriceRule("unsupported excursion type: " + type);
    }

    // ── Behaviour ─────────────────────────────────────────────────────────────────────────────────────

    /** The rule's NET base cost for the party (empty when this kind of rule cannot price the party). */
    public abstract Optional<Money> baseCost(Party party);

    /**
     * Whether this rule's pricing shape belongs to the given excursion {@code type} — per-person rules to
     * per-person types, bracket rules to group-priced ones. A mismatched rule (left behind by a type change)
     * must never win a quote: it would price the party with the wrong arithmetic (D2).
     */
    public abstract boolean matchesType(ExcursionType type);

    /**
     * Whether the rule's windows cover a booking made on {@code bookingDate} for a departure on
     * {@code departureDate} at {@code startTime}. An inactive rule never applies.
     */
    public boolean appliesOn(LocalDate departureDate, LocalDate bookingDate, String startTime) {
        if (!status.isActive()) {
            return false;
        }
        return departureWindow().covers(departureDate)
                && bookingWindow().covers(bookingDate)
                && startTimeSet().matches(startTime);
    }

    /** Mark the rule inactive (no-op if already inactive). Reports whether anything changed. */
    public boolean deactivate() {
        if (!status.isActive()) {
            return false;
        }
        status = PriceRuleStatus.INACTIVE;
        deactivatedAt = Instant.now();
        return true;
    }

    /** Like {@link #parseAmount} but a blank/null amount yields zero in the currency (for optional price parts). */
    protected static Money parseAmountOrZero(String amount, Currency currency) {
        return (amount == null || amount.isBlank()) ? Money.zero(currency) : parseAmount(amount, currency);
    }

    /** Parse a non-negative {@link Money} from a decimal string in the given currency (shared by subclasses). */
    protected static Money parseAmount(String amount, Currency currency) {
        if (amount == null || amount.isBlank()) {
            throw new CommercialsException.InvalidPriceRule("a price amount is required");
        }
        BigDecimal value;
        try {
            value = new BigDecimal(amount.trim());
        } catch (NumberFormatException e) {
            throw new CommercialsException.InvalidPriceRule("invalid price amount: " + amount);
        }
        if (value.signum() < 0) {
            throw new CommercialsException.InvalidPriceRule("a price amount must not be negative");
        }
        return Money.of(value, currency);
    }

    // ── Accessors ─────────────────────────────────────────────────────────────────────────────────────

    public UUID id() {
        return id;
    }

    public UUID excursionId() {
        return excursionId;
    }

    public DepartureWindow departureWindow() {
        return departure;
    }

    /** The booking window; an all-absent (unbounded) window reads back as {@code null}, so default it here. */
    public BookingWindow bookingWindow() {
        return booking != null ? booking : new BookingWindow(null, null);
    }

    public StartTimes startTimeSet() {
        return startTimes != null ? startTimes : StartTimes.of(List.of());
    }

    public Priority priority() {
        return priority;
    }

    /** The rule's lifecycle status (see {@link PriceRuleStatus}). */
    public PriceRuleStatus status() {
        return status;
    }

    public boolean isActive() {
        return status.isActive();
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant deactivatedAt() {
        return deactivatedAt;
    }

    /** The admin who created this rule (audited); null for system-created rows. */
    public UUID createdBy() {
        return createdBy;
    }

    /** The admin who retired this rule — meaningful only when {@link #deactivatedAt} is set. */
    public UUID retiredBy() {
        return deactivatedAt != null ? updatedBy : null;
    }
}
