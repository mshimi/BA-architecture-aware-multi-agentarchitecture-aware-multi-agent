package com.example.demo.cart.internal.external;

import com.example.demo.promocode.PromoCodeProvider;
import com.example.demo.promocode.PromoCodeRedemptions;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.supplier.ServiceType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code promocode} module — the single place the booking module resolves and records
 * promo codes. Wraps both promocode ports ({@link PromoCodeProvider} read, {@link PromoCodeRedemptions} write),
 * confines {@code supplier.ServiceType}, and maps to the booking-owned {@link DiscountInfo} / {@link PromoFailure}.
 */
@Component("cartPromocodeGateway")
public class PromocodeGateway {

    private final PromoCodeProvider promoCodes;
    private final PromoCodeRedemptions redemptions;

    PromocodeGateway(PromoCodeProvider promoCodes, PromoCodeRedemptions redemptions) {
        this.promoCodes = promoCodes;
        this.redemptions = redemptions;
    }

    /**
     * The discount {@code code} grants for an excursion departure, or the first {@link PromoFailure} that
     * rejects it.
     *
     * @param customerId  the signed-in booker, or null for a guest — a code reserved for named customers refuses
     *                    a guest outright, since with no id there is nothing to check its allowance against
     * @param basketTotal what the customer is spending on excursions in this order, in {@code currency}, for a
     *                    code that carries a minimum spend. The <em>order</em> total, not this line's: a floor
     *                    of 100 must not reject a basket of 120 merely because it is three lines of 40
     */
    public Result<DiscountInfo, PromoFailure> excursionDiscount(String code, LocalDate departureDate,
            String timeSlot, LocalDate bookingDate, UUID supplierId, UUID customerId, BigDecimal basketTotal,
            Currency currency) {
        return promoCodes.discountFor(new PromoCodeProvider.Request(
                        code, departureDate, timeSlot, bookingDate, supplierId, ServiceType.EXCURSIONS,
                        customerId, basketTotal, currency))
                .fold(discount -> Result.<DiscountInfo, PromoFailure>success(new DiscountInfo(
                                discount.promoCodeId(), discount.percentage(), discount.maxDiscountAmount(),
                                discount.capCurrency())),
                        failure -> Result.<DiscountInfo, PromoFailure>failure(toFailure(failure)));
    }

    /** Record that {@code orderId} consumed {@code promoCodeId} (idempotent per order). */
    public void recordRedemption(UUID promoCodeId, UUID orderId) {
        redemptions.record(promoCodeId, orderId);
    }

    /**
     * Record a redemption with what the report needs: who booked it and what the discount took off. The
     * customer is null for a guest checkout, and the amount null when the order froze no discount total.
     */
    public void recordRedemption(UUID promoCodeId, UUID orderId, UUID customerId, BigDecimal discountAmount,
            Currency discountCurrency) {
        redemptions.record(promoCodeId, orderId, customerId, discountAmount, discountCurrency);
    }

    /** Give back the use a cancelled order took. Idempotent, and a no-op when the order used no code. */
    public void reverseRedemption(UUID orderId) {
        redemptions.reverse(orderId);
    }

    private static PromoFailure toFailure(PromoCodeProvider.Failure failure) {
        return switch (failure) {
            case CODE_NOT_FOUND -> PromoFailure.CODE_NOT_FOUND;
            case DEACTIVATED -> PromoFailure.DEACTIVATED;
            case OUTSIDE_BOOKING_WINDOW -> PromoFailure.OUTSIDE_BOOKING_WINDOW;
            case TRAVEL_DATE_NOT_COVERED -> PromoFailure.TRAVEL_DATE_NOT_COVERED;
            case WRONG_SERVICE_TYPE -> PromoFailure.WRONG_SERVICE_TYPE;
            case WRONG_SUPPLIER -> PromoFailure.WRONG_SUPPLIER;
            case FULLY_REDEEMED -> PromoFailure.FULLY_REDEEMED;
            case SIGN_IN_REQUIRED -> PromoFailure.SIGN_IN_REQUIRED;
            case NOT_FOR_THIS_CUSTOMER -> PromoFailure.NOT_FOR_THIS_CUSTOMER;
            case ALREADY_USED_BY_CUSTOMER -> PromoFailure.ALREADY_USED_BY_CUSTOMER;
            case NOT_YET_ACTIVE -> PromoFailure.NOT_YET_ACTIVE;
            case BELOW_MINIMUM_SPEND -> PromoFailure.BELOW_MINIMUM_SPEND;
        };
    }

    /**
     * The booking module's own view of a resolved discount: the code's id, the granted percentage (1–100), and
     * the optional ceiling on what it may take off ({@code maxDiscountAmount}, null when uncapped).
     */
    public record DiscountInfo(UUID promoCodeId, int percentage, BigDecimal maxDiscountAmount,
            Currency capCurrency) {

        public boolean hasCap() {
            return maxDiscountAmount != null && capCurrency != null;
        }
    }

    /** Why a promo code did not apply — the booking-owned mirror of the promocode module's failure reasons. */
    public enum PromoFailure {
        CODE_NOT_FOUND,
        DEACTIVATED,
        OUTSIDE_BOOKING_WINDOW,
        TRAVEL_DATE_NOT_COVERED,
        WRONG_SERVICE_TYPE,
        WRONG_SUPPLIER,
        FULLY_REDEEMED,
        /** Reserved for named customers and the booker is a guest — the one failure the customer can fix now. */
        SIGN_IN_REQUIRED,
        NOT_FOR_THIS_CUSTOMER,
        ALREADY_USED_BY_CUSTOMER,
        NOT_YET_ACTIVE,
        BELOW_MINIMUM_SPEND
    }
}
