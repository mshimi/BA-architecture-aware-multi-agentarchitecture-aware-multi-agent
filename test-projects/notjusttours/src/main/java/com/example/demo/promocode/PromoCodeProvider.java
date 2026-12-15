package com.example.demo.promocode;

import com.example.demo.shared.domain.Result;
import com.example.demo.supplier.ServiceType;
import java.time.LocalDate;
import java.util.UUID;

/**
 * The {@code promocode} module's public port — and its <em>only</em> public API: resolve the discount a
 * promo code grants for a concrete booking. The caller (a booking / checkout flow) passes the departure
 * details, the booking context and the code the customer typed; the port answers with the percentage to
 * apply (plus the {@code promoCodeId} to keep for redemption attribution) or the specific
 * {@link Failure} explaining why the code does not apply — an expected business outcome the caller shows
 * to the customer, hence a {@link Result} rather than an exception (mirroring
 * {@code catalog.BookingPricing}).
 *
 * <p>Codes are matched case-insensitively. A code's optional rules (booking window, travel-date range,
 * service type, supplier) are combined with AND — every rule that is set must pass — and are checked in a
 * fixed order, so the first failing rule determines the {@link Failure}: not found → deactivated →
 * booking window → travel date → service type → supplier → fully redeemed.
 *
 * <p>Resolving is a pure read: it does <strong>not</strong> consume the code. Redemption is recorded
 * separately when the order is confirmed (module-internal; wired to booking later).
 */
public interface PromoCodeProvider {

    /** The discount {@code request.code()} grants for this booking, or the first {@link Failure} that rejects it. */
    Result<Discount, Failure> discountFor(Request request);

    /**
     * One booking to check a code against. {@code timeSlot} ({@code "HH:mm"}) is carried for call-site
     * parity with the booking quote; the current rules are date-granular and ignore it.
     *
     * <p><strong>The zone contract (fixed 2026-08-10):</strong> {@code bookingDate} is the BUSINESS-zone
     * day ({@code BusinessTime.today(clock)} — Africa/Cairo), never the server's. A code's booking window
     * opens and closes with the day where the products run; before this was written down, callers passed
     * the server's default-zone today and a code could open hours early or late depending on the host.
     * {@code departureDate} is inherently a business-zone day (it names a departure).
     */
    record Request(String code, LocalDate departureDate, String timeSlot, LocalDate bookingDate,
            UUID supplierId, ServiceType serviceType,

            /**
             * Who is booking — null for a guest. A code restricted to named customers cannot be checked
             * without one, so a guest is told to sign in rather than told the code is invalid: the code IS
             * valid, they just cannot be recognised as one of its holders yet.
             */
            UUID customerId,

            /**
             * What this line is worth, and in which currency — the base a minimum-spend rule is judged
             * against and a discount cap is measured in. Null skips both rules.
             */
            java.math.BigDecimal lineTotal, com.example.demo.shared.domain.money.Currency currency) {

        /** The shape the pre-customer callers used; keeps a code with no customer or spend rules resolvable. */
        public Request(String code, LocalDate departureDate, String timeSlot, LocalDate bookingDate,
                UUID supplierId, ServiceType serviceType) {
            this(code, departureDate, timeSlot, bookingDate, supplierId, serviceType, null, null, null);
        }
    }

    /**
     * The resolved discount: the percentage (1–100), the code's id (kept for redemption attribution), and the
     * cap if the code carries one — the caller applies the percentage and then trims to the cap, because only
     * the caller knows the final base once every eligible line is summed.
     */
    record Discount(UUID promoCodeId, int percentage, java.math.BigDecimal maxDiscountAmount,
            com.example.demo.shared.domain.money.Currency capCurrency) {

        public Discount(UUID promoCodeId, int percentage) {
            this(promoCodeId, percentage, null, null);
        }

        /** Whether the granted amount must be trimmed. */
        public boolean hasCap() {
            return maxDiscountAmount != null;
        }
    }

    /** Why a code does not apply — the first failing rule in the documented check order. */
    enum Failure {
        /** No promo code exists under the (normalized) code value. */
        CODE_NOT_FOUND,
        /** The code exists but an admin has deactivated it. */
        DEACTIVATED,
        /** The booking date falls outside the code's booking window. */
        OUTSIDE_BOOKING_WINDOW,
        /** The departure date falls outside the code's travel-date range. */
        TRAVEL_DATE_NOT_COVERED,
        /** The code is restricted to a different service type. */
        WRONG_SERVICE_TYPE,
        /** The code is restricted to a different supplier. */
        WRONG_SUPPLIER,
        /** The code's {@code maxRedemptions} limit has been reached. */
        FULLY_REDEEMED,
        /** The code is reserved for named customers and the booker is not signed in. */
        SIGN_IN_REQUIRED,
        /** The code is reserved for named customers and this one is not among them. */
        NOT_FOR_THIS_CUSTOMER,
        /** A customer-scoped code this customer has already used — one redemption each. */
        ALREADY_USED_BY_CUSTOMER,
        /** The code has a start date that has not arrived yet. */
        NOT_YET_ACTIVE,
        /** The booking is worth less than the code's minimum spend. */
        BELOW_MINIMUM_SPEND
    }
}
