package com.example.demo.catalog;

import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * The {@code catalog} module's public pricing port — the single surface other modules (e.g. {@code booking})
 * depend on to price one excursion booking. Like {@code markup}'s {@link com.example.demo.markup.MarkupProvider},
 * it is an interface plus its own value types living in the module root; the implementation lives under
 * {@code internal} and delegates to the quoting use case. Callers never touch the catalog's internal
 * {@code BookingQuote} / {@code Quoting} types.
 *
 * <p>Amounts are supplier <strong>NET</strong> — the platform markup is applied by the caller via the
 * {@code markup} module. The excursion is addressed by its canonical {@code slug} (the storefront handle), and the
 * resolved {@link Quote#excursionId()} plus the commercial reference ids are returned so the caller can record
 * exactly what was priced.
 */
public interface BookingPricing {

    /** Price the booking described by {@code request}; a {@link Failure} when it cannot be quoted. */
    Result<Quote, Failure> quote(Request request);

    /**
     * The seats still sellable for one departure right now, live ledger included — {@code 0} for an unknown
     * slug or a slot that cannot currently be sold (not produced, stop-saled, outside its booking window, or
     * sold out). The payment-initiation hard re-check: a bare count, no pricing, no failure taxonomy —
     * the caller only asks "does this party still fit".
     */
    int remainingSeats(String slug, LocalDate date, String timeSlot);

    /**
     * What to price: the excursion by (canonical) {@code slug}, the departure {@code date} and {@code timeSlot}
     * (an {@code HH:mm} slot), the party ({@code adults} + {@code childrenAges}, one age per child), and the
     * optional pickup {@code areaId} ({@code null} = no transfer chosen).
     *
     * <p>{@code priceOnly} skips the booking-field / amendment enrichment (the quote returns them empty /
     * defaulted) — for callers that only need the money figures, like the storefront's live quote preview, which
     * is latency-sensitive and re-fires on every widget change. Callers that freeze a cart item need the full
     * quote and use the canonical constructor.
     */
    record Request(String slug, LocalDate date, String timeSlot, int adults, List<Integer> childrenAges,
            UUID areaId, boolean priceOnly) {

        /** The full quote (booking fields included) — what the cart's add-item path freezes. */
        public Request(String slug, LocalDate date, String timeSlot, int adults, List<Integer> childrenAges,
                UUID areaId) {
            this(slug, date, timeSlot, adults, childrenAges, areaId, false);
        }
    }

    /**
     * The resolved NET price of the booking plus the commercial reference ids the caller needs to record. Nullable
     * fields are absent when they do not apply (no offer / children policy / cancellation policy / transfer, or a
     * PRIVATE excursion priced as a whole party with a {@code null} {@code adultNet}).
     *
     * <p>{@code offerSaving} is the excursion's best-offer discount in <strong>NET</strong> terms (subtracted from
     * {@code net}; the transfer is never discounted), {@code null} when no offer applies. The caller marks it up
     * alongside the NET prices, so a percentage offer discounts the gross by the same percentage.
     *
     * <p>{@code bookingFields} are the excursion's custom booking fields (e.g. passport) merged from the per-excursion
     * assignment ({@code required} / {@code scope} / {@code sortOrder}) and the field definition
     * ({@code code} / {@code type} / {@code label} / {@code options}); empty when the excursion has none. The caller
     * freezes them onto the cart item for the customer to fill.
     */
    record Quote(
            UUID excursionId,
            UUID supplierId,
            Currency currency,
            UUID scheduleId,
            UUID priceRuleId,
            UUID offerId,
            UUID childrenPolicyId,
            Cancellation cancellation,
            Money adultNet,
            List<ChildNet> childNets,
            Money net,
            Money offerSaving,
            Transfer transfer,
            List<BookingField> bookingFields,
            /**
             * The IANA zone the departure's date and time slot are wall time in — the excursion's own if it
             * overrides, otherwise its city's.
             *
             * <p>Returned so the caller can <strong>freeze</strong> it with the booking. Every deadline the
             * booking later measures — the free-cancellation cutoff, the booking-field amendment window — is
             * "so many hours before 09:00 <em>where it departs from</em>", and that sentence has no meaning
             * without this. Re-deriving it at cancellation time instead would let an edit to the excursion move
             * the deadline of a trip somebody already paid for.
             */
            String zoneId,
            /**
             * The rule governing whether a guest may later change the {@code bookingFields} answers, so the cart
             * can freeze it with them. Always present — an excursion that never chose one quotes the platform
             * default (allowed, 24 hours before the start).
             */
            BookingFieldAmendment bookingFieldAmendment,
            /**
             * ON-REQUEST feature: {@code true} when the supplier must confirm before the customer may pay.
             * The caller FREEZES this onto the cart item — the customer buys what they saw, whatever the
             * excursion's mode says later (see docs/features/on-request-booking.md).
             */
            boolean onRequest) {

        /** One child's resolved NET at their age. */
        public record ChildNet(int age, Money net) {
        }

        /** The frozen cancellation policy — its id, name and refund tiers. Always present on a successful quote. */
        public record Cancellation(UUID id, String name, List<Tier> tiers) {

            /** One refund tier: how many hours before departure it applies, and what percent is refunded. */
            public record Tier(int hoursBeforeDeparture, int refundPercent) {
            }
        }

        /**
         * The resolved transfer surcharge for the requested pickup area (not available when {@code false}), with the
         * pickup window in minutes before the excursion start.
         */
        public record Transfer(UUID areaId, boolean available, Money perPerson, Money total,
                int pickupEarliestMinutes, int pickupLatestMinutes) {
        }

        /**
         * One custom booking field the customer must fill for this excursion — the merged assignment + definition.
         * {@code id} is the field id; {@code code} / {@code type} / {@code label} / {@code placeholder} /
         * {@code helpText} / {@code options} / {@code prefillSource} come from the field definition ({@code options}
         * non-empty only for {@link FieldType#SELECT}); {@code required} / {@code scope} / {@code sortOrder} come from
         * the excursion's assignment. {@code code} / {@code type} / {@code label} are {@code null} when the field
         * definition no longer resolves; {@code prefillSource} is then {@link PrefillSource#NONE}.
         */
        /** Whether guests may change their booking-field answers after booking, and the cut-off in hours. */
        public record BookingFieldAmendment(AmendmentPolicy policy, int hoursBeforeStart) {
        }

        /** Whether guests may change their booking-field answers after booking. */
        public enum AmendmentPolicy {
            ALLOWED,
            DENIED
        }

        public record BookingField(UUID id, String code, FieldType type, Translated<String> label,
                Translated<String> placeholder, Translated<String> helpText, List<String> options, boolean required,
                Scope scope, int sortOrder, PrefillSource prefillSource) {
        }

        /** The input kind of a booking field — drives which control the checkout renders and how the value validates. */
        public enum FieldType {
            TEXT,
            EMAIL,
            TEL,
            DATE,
            SELECT
        }

        /** Whether a booking field is collected once per booking or once per participant (e.g. a passport per pax). */
        public enum Scope {
            PER_BOOKING,
            PER_PARTICIPANT
        }

        /**
         * Where a booking field's value is pre-filled from at add-to-cart time (mirrors the excursionref definition's
         * source, kept catalog-local so callers never depend on {@code excursionref}). {@link #NONE} = no pre-fill.
         */
        public enum PrefillSource {
            NONE,
            CUSTOMER_FULL_NAME,
            CUSTOMER_EMAIL,
            CUSTOMER_PHONE,
            CUSTOMER_NATIONALITY,
            CUSTOMER_BIRTHDATE
        }
    }

    /** Why a booking could not be priced. */
    enum Failure {
        EXCURSION_NOT_FOUND,
        NOT_PUBLISHED,
        NOT_BOOKABLE
    }
}
