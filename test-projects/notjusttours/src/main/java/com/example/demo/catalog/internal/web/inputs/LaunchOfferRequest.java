package com.example.demo.catalog.internal.web.inputs;

import com.example.demo.catalog.internal.domain.commercials.offer.OfferKind;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.LocalDate;
import java.util.List;

/**
 * Body for launching an offer. Which fields apply depends on {@code kind}: {@code percent} for percentage /
 * early-booking, {@code amount} (a decimal string in the excursion's currency) for fixed-price / minus-price, and
 * {@code daysBefore} for early-booking — the domain enforces the per-kind rules. Both windows are fully closed, so
 * all four date bounds are required; {@code startTimes} is optional (empty = every slot).
 *
 * <p>Friendly first-pass validation: required kind + window bounds, amount / start-time (HH:mm on a 5-minute step)
 * formats, and the per-kind shape rules — the discount value that a kind actually uses must be present and in range,
 * and the ones it ignores must be left at their empty value ({@code amount} blank, {@code percent}/{@code daysBefore}
 * 0). The deeper invariants are still enforced by the domain ({@code Offer.create}). A class (not a record) so it can
 * carry the {@code @AssertTrue} cross-field checks; deserialized and accessed exactly like the record it replaced.
 */
public class LaunchOfferRequest {

    @NotNull(message = "an offer kind is required")
    private final OfferKind kind;

    // Boxed, not int: these three are optional per kind, and Jackson refuses a missing primitive creator arg.
    @Min(value = 0, message = "percent must not be negative")
    @Max(value = 100, message = "percent must not exceed 100")
    private final Integer percent;

    @Pattern(regexp = "^\\d+(\\.\\d+)?$", message = "amount must be a non-negative decimal value")
    private final String amount;

    @PositiveOrZero(message = "daysBefore must not be negative")
    private final Integer daysBefore;

    @NotNull(message = "a departure window start date is required")
    private final LocalDate startFrom;

    @NotNull(message = "a departure window end date is required")
    private final LocalDate startTill;

    @NotNull(message = "a booking window start date is required")
    private final LocalDate bookingFrom;

    @NotNull(message = "a booking window end date is required")
    private final LocalDate bookingTill;

    private final List<@Pattern(regexp = "^([01][0-9]|2[0-3]):[0-5][05]$",
            message = "each start time must be HH:mm with minutes in 5-minute steps (00, 05, ..., 55)") String> startTimes;

    private final Integer priority;

    public LaunchOfferRequest(OfferKind kind, Integer percent, String amount, Integer daysBefore, LocalDate startFrom,
            LocalDate startTill, LocalDate bookingFrom, LocalDate bookingTill, List<String> startTimes,
            Integer priority) {
        this.kind = kind;
        this.percent = percent;
        this.amount = amount;
        this.daysBefore = daysBefore;
        this.startFrom = startFrom;
        this.startTill = startTill;
        this.bookingFrom = bookingFrom;
        this.bookingTill = bookingTill;
        this.startTimes = startTimes;
        this.priority = priority;
    }

    // ── Accessors (record-style, so callers stay unchanged) ─────────────────────────────────────────────

    public OfferKind kind() {
        return kind;
    }

    public Integer percent() {
        return percent;
    }

    public String amount() {
        return amount;
    }

    public Integer daysBefore() {
        return daysBefore;
    }

    public LocalDate startFrom() {
        return startFrom;
    }

    public LocalDate startTill() {
        return startTill;
    }

    public LocalDate bookingFrom() {
        return bookingFrom;
    }

    public LocalDate bookingTill() {
        return bookingTill;
    }

    public List<String> startTimes() {
        return startTimes;
    }

    public Integer priority() {
        return priority;
    }

    // ── Cross-field / per-kind validation ───────────────────────────────────────────────────────────────

    /** The departure window end must not fall before its start. */
    @AssertTrue(message = "the departure window end (startTill) must not be before its start (startFrom)")
    public boolean isDepartureWindowValid() {
        return startFrom == null || startTill == null || !startTill.isBefore(startFrom);
    }

    /** The booking window end must not fall before its start. */
    @AssertTrue(message = "the booking window end (bookingTill) must not be before its start (bookingFrom)")
    public boolean isBookingWindowValid() {
        return bookingFrom == null || bookingTill == null || !bookingTill.isBefore(bookingFrom);
    }

    /** An amount is required for FIXED_PRICE / MINUS_PRICE and must be absent for the percentage-based kinds. */
    @AssertTrue(message = "amount is required for FIXED_PRICE / MINUS_PRICE and must be omitted for the other kinds")
    public boolean isAmountShapeValid() {
        if (kind == null) {
            return true; // @NotNull already reports the missing kind
        }
        boolean hasAmount = amount != null && !amount.isBlank();
        return usesAmount() == hasAmount;
    }

    /** The percentage-based kinds need a percent of 1–100; the amount-based kinds must leave it 0/omitted. */
    @AssertTrue(message = "percent must be 1–100 for PERCENTAGE_DISCOUNT / EARLY_BOOKING and 0 for the amount-based kinds")
    public boolean isPercentShapeValid() {
        if (kind == null) {
            return true;
        }
        int value = percent == null ? 0 : percent;
        return usesPercent() ? value >= 1 && value <= 100 : value == 0;
    }

    /** Early-booking needs a lead time of at least one day; every other kind must leave {@code daysBefore} 0/omitted. */
    @AssertTrue(message = "daysBefore must be >= 1 for EARLY_BOOKING and 0 for every other kind")
    public boolean isDaysBeforeShapeValid() {
        if (kind == null) {
            return true;
        }
        int value = daysBefore == null ? 0 : daysBefore;
        return kind == OfferKind.EARLY_BOOKING ? value >= 1 : value == 0;
    }

    private boolean usesAmount() {
        return kind == OfferKind.FIXED_PRICE || kind == OfferKind.MINUS_PRICE;
    }

    private boolean usesPercent() {
        return kind == OfferKind.PERCENTAGE_DISCOUNT || kind == OfferKind.EARLY_BOOKING;
    }
}
