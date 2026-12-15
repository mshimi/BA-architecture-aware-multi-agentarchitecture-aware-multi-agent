package com.example.demo.transfers.internal.domain.suppliertransfer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The configuration entity — above all {@link SupplierTransferConfig#price}, because it is the single place a
 * transfer's currency is stamped onto money. Every trip price in the aggregate is minted here; if this method
 * ever used the wrong currency, every trip registered afterwards would carry it.
 */
class SupplierTransferConfigTest {

    private final UUID supplierId = UUID.randomUUID();

    private SupplierTransferConfig configIn(Currency currency) {
        return SupplierTransferConfig.create(supplierId, CancellationPolicy.defaults(), 365, 48, currency);
    }

    // ── price: minting money in the config currency ─────────────────────────────────

    @Test
    void priceMintsMoneyInTheConfigsOwnCurrency() {
        SupplierTransferConfig usd = configIn(Currency.USD);

        assertThat(usd.price(new BigDecimal("100.00")))
                .isEqualTo(Money.of(new BigDecimal("100.00"), Currency.USD));
    }

    @Test
    void priceNormalisesTheAmountToTheCurrencysFractionDigits() {
        // Money rounds HALF_UP at the currency's fraction digits — a supplier keying "99.995" gets a
        // well-defined 100.00, not a 5-decimal price that can never be settled.
        SupplierTransferConfig eur = configIn(Currency.EUR);

        assertThat(eur.price(new BigDecimal("99.995")))
                .isEqualTo(Money.of(new BigDecimal("100.00"), Currency.EUR));
        assertThat(eur.price(new BigDecimal("99.994")))
                .isEqualTo(Money.of(new BigDecimal("99.99"), Currency.EUR));
    }

    @Test
    void afterACurrencyUpdateNewPricesAreMintedInTheNewCurrency() {
        // The other half of the currency-change invariant: the aggregate removes the old trips (D1) AND every
        // trip registered afterwards must price in the new currency — both are needed to keep one transfer in
        // one currency.
        SupplierTransferConfig config = configIn(Currency.USD);

        config.update(CancellationPolicy.defaults(), 365, 48, Currency.EUR);

        assertThat(config.price(new BigDecimal("50.00")).currency()).isEqualTo(Currency.EUR);
    }

    // ── update: reporting the currency change ───────────────────────────────────────

    @Test
    void updateReportsWhetherTheCurrencyChanged() {
        // The boolean is the aggregate's only trigger for the remove-all-trips cascade; a false negative here
        // is exactly the D1 stale-price defect.
        SupplierTransferConfig config = configIn(Currency.USD);

        assertThat(config.update(CancellationPolicy.defaults(), 180, 24, Currency.USD)).isFalse();
        assertThat(config.update(CancellationPolicy.defaults(), 180, 24, Currency.EUR)).isTrue();
        assertThat(config.currency()).isEqualTo(Currency.EUR);
    }

    // ── Booking-rule bounds ─────────────────────────────────────────────────────────

    @Test
    void bookingRulesMustNotBeNegative() {
        assertThatThrownBy(() -> SupplierTransferConfig.create(supplierId, CancellationPolicy.defaults(),
                -1, 48, Currency.EUR)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SupplierTransferConfig.create(supplierId, CancellationPolicy.defaults(),
                365, -1, Currency.EUR)).isInstanceOf(IllegalArgumentException.class);

        SupplierTransferConfig config = configIn(Currency.EUR);
        assertThatThrownBy(() -> config.update(CancellationPolicy.defaults(), -1, 48, Currency.EUR))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void zeroIsAValidBoundForBothWindows() {
        // horizonDays 0 = bookable today only; releaseHours 0 = bookable up to departure. Both are edge
        // configurations a supplier may genuinely want; rejecting them would be a silent product decision.
        SupplierTransferConfig config = SupplierTransferConfig.create(supplierId, CancellationPolicy.defaults(),
                0, 0, Currency.EUR);

        assertThat(config.price(BigDecimal.ONE).currency()).isEqualTo(Currency.EUR);
    }

    // ── defaults ────────────────────────────────────────────────────────────────────

    @Test
    void theDefaultsAreEurWithTheDocumentedBookingWindow() {
        // These defaults are what resetConfiguration swaps in — the fixed D2 path treats "reset from any other
        // currency" as a currency change precisely because this factory is hard-wired to EUR.
        SupplierTransferConfig defaults = SupplierTransferConfig.defaults(supplierId);

        assertThat(defaults.currency()).isEqualTo(Currency.EUR);
        assertThat(defaults.price(new BigDecimal("10.00")).currency()).isEqualTo(Currency.EUR);
    }
}
