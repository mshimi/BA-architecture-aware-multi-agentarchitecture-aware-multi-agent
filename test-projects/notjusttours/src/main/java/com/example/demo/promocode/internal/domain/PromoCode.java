package com.example.demo.promocode.internal.domain;

import com.example.demo.promocode.PromoCodeProvider;
import com.example.demo.supplier.ServiceType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One promo code: a percentage discount plus the optional rules that gate it — a travel-date range
 * (departure must fall inside), a booking window (booking date must fall inside), a service type and a
 * specific supplier. Every rule that is set must pass ({@link #checkEligibility}); a null column means
 * "no restriction on that dimension" (the {@code Markup} convention).
 *
 * <p>{@code code} is stored normalized (uppercase, see {@link Codes#normalize}) under a unique index —
 * lookup is therefore case-insensitive. {@code maxRedemptions} caps usage (null = unlimited, 1 =
 * single-use); {@code redeemedCount} is a denormalized counter so eligibility stays a single-row read — the
 * {@code promo_code_redemptions} rows remain the audit source of truth.
 *
 * <p><strong>The cap is enforced in SQL, not here.</strong> {@code redeemedCount} is incremented by
 * {@code PromoCodeRepository.tryRedeem}, a conditional update that takes a slot only while the code is active and
 * below {@code maxRedemptions}. This aggregate has no {@code @Version} and deliberately exposes no unguarded
 * increment: a load-modify-save would lose concurrent updates, and the cap has to hold at *redemption* time —
 * eligibility is checked at apply time, potentially hours earlier, so without the SQL guard any number of orders
 * could hold a code's last slot and all of them pay. {@code checkEligibility}'s {@code FULLY_REDEEMED} is the
 * early, friendly rejection; {@code tryRedeem} is the one that actually holds.
 *
 * <p>Attribution: {@code partnerId} points at the {@link Partner} (agency worker or street promoter)
 * whose printed list / street marketing sourced the client; {@code batchId} groups the codes generated
 * together so a worker's sheet can be reprinted as one unit.
 */
@Entity
@Table(name = "promo_codes", indexes = {
        @Index(name = "ux_promo_codes_code", columnList = "code", unique = true),
        @Index(name = "idx_promo_codes_partner", columnList = "partner_id"),
        @Index(name = "idx_promo_codes_batch", columnList = "batch_id")})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PromoCode {

    @Id
    @Column(name = "id")
    private UUID id;

    /** The normalized (uppercase) code value customers type — unique. */
    @Column(name = "code", nullable = false, length = 32)
    private String code;

    /** The discount, in whole percent (1–100). */
    @Column(name = "percentage", nullable = false)
    private int percentage;

    /** Travel-date range: the departure date must fall inside [{@code travelFrom}, {@code travelTill}]. */
    @Column(name = "travel_from")
    private LocalDate travelFrom;

    @Column(name = "travel_till")
    private LocalDate travelTill;

    /** Booking window: the booking date must fall inside [{@code bookingFrom}, {@code bookingTill}]. */
    @Column(name = "booking_from")
    private LocalDate bookingFrom;

    @Column(name = "booking_till")
    private LocalDate bookingTill;

    /** Null = any service type. */
    @Enumerated(EnumType.STRING)
    @Column(name = "service_type")
    private ServiceType serviceType;

    /** Null = any supplier. */
    @Column(name = "supplier_id")
    private UUID supplierId;

    /** Redemption cap: null = unlimited, 1 = single-use. */
    @Column(name = "max_redemptions")
    private Integer maxRedemptions;

    @Column(name = "redeemed_count", nullable = false)
    private int redeemedCount;

    /** Attribution: the worker / promoter whose marketing sourced the client; null = house code. */
    @Column(name = "partner_id")
    private UUID partnerId;

    /**
     * The customers this code is reserved for; empty = anybody may use it.
     *
     * <p>Stored as a jsonb array rather than a join table: it is read whole on every resolution, never joined
     * against, and a code names a handful of people at most. A code with names in here is a different KIND of
     * code — it cannot be resolved for a guest at all, because there is nobody to match.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "customer_ids")
    private Set<UUID> customerIds;

    /** The code does nothing before this moment; null = live as soon as it is created. */
    @Column(name = "activates_at")
    private Instant activatesAt;

    /** The booking must be worth at least this much before the code applies; null = no floor. */
    @Column(name = "min_spend_amount")
    private BigDecimal minSpendAmount;

    /** The most this code will ever take off, however large the booking; null = uncapped. */
    @Column(name = "max_discount_amount")
    private BigDecimal maxDiscountAmount;

    /**
     * The currency both money rules are expressed in. One column for both because a code quoting its floor in
     * EUR and its cap in USD would be a rule nobody could reason about.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "money_currency", length = 3)
    private Currency moneyCurrency;

    /** Groups the codes generated together as one printable batch; null for single creates. */
    @Column(name = "batch_id")
    private UUID batchId;

    @Column(name = "note")
    private String note;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "created_by_admin_id", nullable = false)
    private UUID createdByAdminId;

    @Column(name = "deactivated_at")
    private Instant deactivatedAt;

    @Column(name = "deactivated_by_admin_id")
    private UUID deactivatedByAdminId;

    private PromoCode(UUID id, String code, int percentage, LocalDate travelFrom, LocalDate travelTill,
            LocalDate bookingFrom, LocalDate bookingTill, ServiceType serviceType, UUID supplierId,
            Integer maxRedemptions, UUID partnerId, UUID batchId, String note, UUID createdByAdminId) {
        this.id = id;
        this.code = code;
        this.percentage = percentage;
        this.travelFrom = travelFrom;
        this.travelTill = travelTill;
        this.bookingFrom = bookingFrom;
        this.bookingTill = bookingTill;
        this.serviceType = serviceType;
        this.supplierId = supplierId;
        this.maxRedemptions = maxRedemptions;
        this.redeemedCount = 0;
        this.partnerId = partnerId;
        this.batchId = batchId;
        this.note = note;
        this.active = true;
        this.createdAt = Instant.now();
        this.createdByAdminId = createdByAdminId;
    }

    /**
     * Author a new active promo code. {@code normalizedCode} must already be normalized (the caller went
     * through {@link Codes}); percentage, windows and the redemption cap are validated here.
     *
     * @throws PromoCodeException.InvalidPercentage    when percentage is outside 1–100
     * @throws PromoCodeException.InvalidWindow        when a window is half-set or inverted
     * @throws PromoCodeException.InvalidMaxRedemptions when a cap below 1 is given
     */
    public static PromoCode create(String normalizedCode, int percentage, LocalDate travelFrom,
            LocalDate travelTill, LocalDate bookingFrom, LocalDate bookingTill, ServiceType serviceType,
            UUID supplierId, Integer maxRedemptions, UUID partnerId, UUID batchId, String note,
            UUID createdByAdminId) {
        if (percentage < 1 || percentage > 100) {
            throw new PromoCodeException.InvalidPercentage(percentage);
        }
        requireWindow("travel", travelFrom, travelTill);
        requireWindow("booking", bookingFrom, bookingTill);
        if (maxRedemptions != null && maxRedemptions < 1) {
            throw new PromoCodeException.InvalidMaxRedemptions(maxRedemptions);
        }
        return new PromoCode(UUID.randomUUID(), normalizedCode, percentage, travelFrom, travelTill,
                bookingFrom, bookingTill, serviceType, supplierId, maxRedemptions, partnerId, batchId,
                note == null || note.isBlank() ? null : note.trim(), createdByAdminId);
    }

    /**
     * Attach the optional rules a code may carry beyond its windows: the customers it is reserved for, the
     * moment it goes live, and the money floor / ceiling.
     *
     * <p>Applied after {@link #create} rather than widening a factory that already takes thirteen arguments —
     * and because all four are genuinely optional: most codes carry none of them.
     *
     * @throws PromoCodeException.InvalidWindow when the money rules are given without a currency or are negative
     */
    public PromoCode restrictTo(Set<UUID> customers, Instant activatesAt, BigDecimal minSpend,
            BigDecimal maxDiscount, Currency currency) {
        if ((minSpend != null || maxDiscount != null) && currency == null) {
            throw new PromoCodeException.InvalidWindow("a money rule needs the currency it is expressed in");
        }
        if (minSpend != null && minSpend.signum() < 0) {
            throw new PromoCodeException.InvalidWindow("the minimum spend cannot be negative");
        }
        if (maxDiscount != null && maxDiscount.signum() <= 0) {
            throw new PromoCodeException.InvalidWindow("the discount cap must be more than zero");
        }
        // No rule relating the floor to the ceiling. They answer different questions — the floor is the spend
        // that qualifies, the ceiling is what we are willing to give away — and every ordering of the two is a
        // configuration somebody means: "spend €50+, 20% off, up to €100 off" is the ordinary capped promo, and
        // a ceiling below the floor is merely a stingy one.
        this.customerIds = customers == null || customers.isEmpty() ? null : Set.copyOf(customers);
        this.activatesAt = activatesAt;
        this.minSpendAmount = minSpend;
        this.maxDiscountAmount = maxDiscount;
        this.moneyCurrency = minSpend == null && maxDiscount == null ? null : currency;
        return this;
    }

    private static void requireWindow(String label, LocalDate from, LocalDate till) {
        if (from == null && till == null) {
            return;
        }
        if (from == null || till == null) {
            throw new PromoCodeException.InvalidWindow(label + " window needs both bounds");
        }
        if (till.isBefore(from)) {
            throw new PromoCodeException.InvalidWindow(label + " window end is before its start");
        }
    }

    /**
     * The first rule this booking fails, or empty when the code applies. Fixed check order (documented on
     * the port): deactivated → booking window → travel date → service type → supplier → fully redeemed.
     */
    public Optional<PromoCodeProvider.Failure> checkEligibility(LocalDate departureDate, LocalDate bookingDate,
            UUID supplierId, ServiceType serviceType, Instant now) {
        return checkEligibility(departureDate, bookingDate, supplierId, serviceType, null, false, null, null, now);
    }

    /**
     * The same check with the caller's customer and money context. The extra arguments only matter to a code
     * that carries the matching rule, which is why the short form above stays honest for the majority that
     * do not: passing no customer to an unrestricted code is not a missing argument, it is the normal case.
     */
    public Optional<PromoCodeProvider.Failure> checkEligibility(LocalDate departureDate, LocalDate bookingDate,
            UUID supplierId, ServiceType serviceType, UUID customerId, boolean alreadyUsedByCustomer,
            BigDecimal lineTotal, Currency currency, Instant now) {
        if (!active) {
            return Optional.of(PromoCodeProvider.Failure.DEACTIVATED);
        }
        if (activatesAt != null && now.isBefore(activatesAt)) {
            return Optional.of(PromoCodeProvider.Failure.NOT_YET_ACTIVE);
        }
        // The customer rules come BEFORE the date and money ones on purpose. "This code is not yours" is the
        // truest thing to say to somebody holding a code meant for another account, and a guest hearing
        // "outside the booking window" would keep trying rather than sign in.
        if (isCustomerScoped()) {
            if (customerId == null) {
                return Optional.of(PromoCodeProvider.Failure.SIGN_IN_REQUIRED);
            }
            if (!customerIds.contains(customerId)) {
                return Optional.of(PromoCodeProvider.Failure.NOT_FOR_THIS_CUSTOMER);
            }
            if (alreadyUsedByCustomer) {
                return Optional.of(PromoCodeProvider.Failure.ALREADY_USED_BY_CUSTOMER);
            }
        }
        if (!covers(bookingFrom, bookingTill, bookingDate)) {
            return Optional.of(PromoCodeProvider.Failure.OUTSIDE_BOOKING_WINDOW);
        }
        if (!covers(travelFrom, travelTill, departureDate)) {
            return Optional.of(PromoCodeProvider.Failure.TRAVEL_DATE_NOT_COVERED);
        }
        if (this.serviceType != null && this.serviceType != serviceType) {
            return Optional.of(PromoCodeProvider.Failure.WRONG_SERVICE_TYPE);
        }
        if (this.supplierId != null && !this.supplierId.equals(supplierId)) {
            return Optional.of(PromoCodeProvider.Failure.WRONG_SUPPLIER);
        }
        if (maxRedemptions != null && redeemedCount >= maxRedemptions) {
            return Optional.of(PromoCodeProvider.Failure.FULLY_REDEEMED);
        }
        // Last, because it is the only rule the customer can act on right now: told this after every other
        // check has passed, "spend a little more" is a next step rather than a red herring.
        if (minSpendAmount != null && belowMinimumSpend(lineTotal, currency)) {
            return Optional.of(PromoCodeProvider.Failure.BELOW_MINIMUM_SPEND);
        }
        return Optional.empty();
    }

    /**
     * Whether the booking misses the floor. A total in another currency is NOT converted here — the domain
     * holds no rates and inventing one would silently move the threshold. A mismatched currency therefore
     * passes: letting a discount through is recoverable, wrongly refusing one at checkout is not.
     */
    private boolean belowMinimumSpend(BigDecimal lineTotal, Currency currency) {
        if (lineTotal == null || currency == null || currency != moneyCurrency) {
            return false;
        }
        return lineTotal.compareTo(minSpendAmount) < 0;
    }

    /** The customers this code is reserved for; empty when anybody may use it. */
    public Set<UUID> customerIds() {
        return customerIds == null ? Set.of() : Set.copyOf(customerIds);
    }

    /** Whether the code names specific customers — what makes it unusable in a guest checkout. */
    public boolean isCustomerScoped() {
        return customerIds != null && !customerIds.isEmpty();
    }

    public BigDecimal maxDiscountAmount() {
        return maxDiscountAmount;
    }

    public BigDecimal minSpendAmount() {
        return minSpendAmount;
    }

    public Currency moneyCurrency() {
        return moneyCurrency;
    }

    public Instant activatesAt() {
        return activatesAt;
    }

    /** Inclusive [from, till] coverage; an unset window (both null) covers everything. Null date fails a set window. */
    private static boolean covers(LocalDate from, LocalDate till, LocalDate date) {
        if (from == null && till == null) {
            return true;
        }
        return date != null && !date.isBefore(from) && !date.isAfter(till);
    }

    /**
     * Count one redemption <strong>in memory only</strong> — for tests that need to walk a code up to its cap.
     *
     * <p>Not the production path: real redemptions go through {@code PromoCodeRepository.tryRedeem}, whose
     * conditional update is what actually enforces {@code maxRedemptions} and survives concurrency. Calling this and
     * saving the entity would reintroduce the lost-update race it replaced.
     */
    void countRedemptionInMemory() {
        this.redeemedCount++;
    }

    /** Flip this code to inactive, recording who and when. Returns {@code false} if already inactive. */
    public boolean deactivate(UUID adminId) {
        if (!active) {
            return false;
        }
        this.active = false;
        this.deactivatedAt = Instant.now();
        this.deactivatedByAdminId = adminId;
        return true;
    }

    public UUID id() {
        return id;
    }

    public String code() {
        return code;
    }

    public int percentage() {
        return percentage;
    }

    public LocalDate travelFrom() {
        return travelFrom;
    }

    public LocalDate travelTill() {
        return travelTill;
    }

    public LocalDate bookingFrom() {
        return bookingFrom;
    }

    public LocalDate bookingTill() {
        return bookingTill;
    }

    public ServiceType serviceType() {
        return serviceType;
    }

    public UUID supplierId() {
        return supplierId;
    }

    public Integer maxRedemptions() {
        return maxRedemptions;
    }

    public int redeemedCount() {
        return redeemedCount;
    }

    public UUID partnerId() {
        return partnerId;
    }

    public UUID batchId() {
        return batchId;
    }

    public String note() {
        return note;
    }

    public boolean isActive() {
        return active;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant deactivatedAt() {
        return deactivatedAt;
    }
}
