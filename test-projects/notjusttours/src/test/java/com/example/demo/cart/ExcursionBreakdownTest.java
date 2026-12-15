package com.example.demo.cart;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.cart.ExcursionBreakdown.PaxType;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The sales / cost totals of an {@link ExcursionBreakdown}. {@code grandTotal} is the sales side (what the
 * customer pays); {@link ExcursionBreakdown#costTotal()} is the supplier-cost side — the input the
 * {@code Booking} freezes as its {@code cost} — computed as {@code excursion cost − offer cost + transfer cost}.
 */
class ExcursionBreakdownTest {

    private static Money eur(String amount) {
        return Money.of(new BigDecimal(amount), Currency.EUR);
    }

    /** A marked-up price from a NET cost at the default 50% markup. */
    private static MarkedUpPrice marked(String cost) {
        return MarkedUpPrice.of(eur(cost), new BigDecimal("50"));
    }

    @Test
    void costTotalIsExcursionMinusOfferPlusTransfer() {
        // excursion NET 100 (sales 150), offer NET 10 (sales 15), transfer NET 20 (sales 30).
        ExcursionBreakdown bd = ExcursionBreakdown.of(
                List.of(new ExcursionBreakdown.PaxPrice(PaxType.ADULT, null, marked("100"))),
                marked("10"),
                marked("20"));

        // sales side: excursionFinal (150 − 15) + transfer 30 = 165.
        assertThat(bd.grandTotal()).isEqualTo(eur("165.00"));
        // cost side: 100 − 10 + 20 = 110.
        assertThat(bd.costTotal()).isEqualTo(eur("110.00"));
        assertThat(bd.costTotal().currency()).isEqualTo(Currency.EUR);
    }

    @Test
    void costTotalWithoutOfferOrTransferIsJustTheExcursionCost() {
        ExcursionBreakdown bd = ExcursionBreakdown.of(
                List.of(new ExcursionBreakdown.PaxPrice(PaxType.ADULT, null, marked("80"))),
                null,
                null);

        assertThat(bd.grandTotal()).isEqualTo(eur("120.00")); // 80 + 50%
        assertThat(bd.costTotal()).isEqualTo(eur("80.00"));
    }
}
