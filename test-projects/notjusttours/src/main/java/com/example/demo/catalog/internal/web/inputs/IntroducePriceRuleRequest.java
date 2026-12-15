package com.example.demo.catalog.internal.web.inputs;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;
import java.util.List;

/**
 * Body for introducing a price rule. Which pricing fields apply is chosen from the excursion's type:
 * {@code pricePerPerson} for a Shared (per-person) excursion, {@code brackets} for a Private (group-bracket) one —
 * the domain rejects the mismatched shape. Amounts are non-negative decimal strings, built in the excursion's
 * currency; {@code priority} defaults (non-positive → the domain default) so it carries no constraint.
 *
 * <p>Friendly first-pass validation: required {@code startFrom}, amount + start-time (HH:mm on a 5-minute step)
 * formats, valid bracket pax ranges, and the cross-field rules — exactly one pricing shape (per-person XOR
 * brackets) and each window's end not before its start. The deeper invariants (structure/type coherence,
 * non-overlapping brackets) are enforced by the domain ({@code PriceRule.create}). A class (not a record) so it can
 * carry the {@code @AssertTrue} cross-field checks; deserialized and accessed exactly like the record it replaced.
 */
public class IntroducePriceRuleRequest {

    @Pattern(regexp = "^\\d+(\\.\\d+)?$", message = "pricePerPerson must be a non-negative decimal amount")
    private final String pricePerPerson;

    private final List<@Valid BracketRequest> brackets;

    @NotNull(message = "a departure window start date is required")
    private final LocalDate startFrom;

    private final LocalDate startTill;

    private final LocalDate bookingFrom;

    private final LocalDate bookingTill;

    private final List<@Pattern(regexp = "^([01][0-9]|2[0-3]):[0-5][05]$",
            message = "each start time must be HH:mm with minutes in 5-minute steps (00, 05, ..., 55)") String> startTimes;

    /** Boxed, not {@code int}: the field is optional and Jackson refuses a missing primitive creator arg. */
    private final Integer priority;

    public IntroducePriceRuleRequest(String pricePerPerson, List<BracketRequest> brackets, LocalDate startFrom,
            LocalDate startTill, LocalDate bookingFrom, LocalDate bookingTill, List<String> startTimes,
            Integer priority) {
        this.pricePerPerson = pricePerPerson;
        this.brackets = brackets;
        this.startFrom = startFrom;
        this.startTill = startTill;
        this.bookingFrom = bookingFrom;
        this.bookingTill = bookingTill;
        this.startTimes = startTimes;
        this.priority = priority;
    }

    // ── Accessors (record-style, so callers stay unchanged) ─────────────────────────────────────────────

    public String pricePerPerson() {
        return pricePerPerson;
    }

    public List<BracketRequest> brackets() {
        return brackets;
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

    // ── Cross-field validation ──────────────────────────────────────────────────────────────────────────

    /** Exactly one pricing shape: a per-person price (Shared) or group brackets (Private), never both or neither. */
    @AssertTrue(message = "provide exactly one of: a per-person price (Shared) or group brackets (Private)")
    public boolean isPricingShapeValid() {
        boolean hasPerPerson = pricePerPerson != null && !pricePerPerson.isBlank();
        boolean hasBrackets = brackets != null && !brackets.isEmpty();
        return hasPerPerson ^ hasBrackets;
    }

    /** The departure window end must not fall before its start (when an end is given). */
    @AssertTrue(message = "the departure window end (startTill) must not be before its start (startFrom)")
    public boolean isDepartureWindowValid() {
        return startFrom == null || startTill == null || !startTill.isBefore(startFrom);
    }

    /** The booking window end must not fall before its start (when both are given). */
    @AssertTrue(message = "the booking window end (bookingTill) must not be before its start (bookingFrom)")
    public boolean isBookingWindowValid() {
        return bookingFrom == null || bookingTill == null || !bookingTill.isBefore(bookingFrom);
    }

    /**
     * One group-size bracket: an inclusive pax range ({@code paxTo} null = open upper end) priced as
     * {@code basePrice + pricePerPerson × pax} — a required flat whole-group {@code basePrice} and an optional
     * per-head {@code pricePerPerson} (omit/blank = none).
     */
    public record BracketRequest(
            @Positive(message = "a bracket must start at pax >= 1") int paxFrom,
            @Positive(message = "a bracket's upper pax must be positive") Integer paxTo,
            @NotBlank(message = "a bracket base price is required")
            @Pattern(regexp = "^\\d+(\\.\\d+)?$", message = "basePrice must be a non-negative decimal amount")
            String basePrice,
            @Pattern(regexp = "^\\d+(\\.\\d+)?$", message = "pricePerPerson must be a non-negative decimal amount")
            String pricePerPerson) {

        /** The upper pax (when set) must not be below the lower pax. */
        @AssertTrue(message = "a bracket's upper pax must not be below its lower pax")
        public boolean isPaxRangeValid() {
            return paxTo == null || paxTo >= paxFrom;
        }
    }
}
