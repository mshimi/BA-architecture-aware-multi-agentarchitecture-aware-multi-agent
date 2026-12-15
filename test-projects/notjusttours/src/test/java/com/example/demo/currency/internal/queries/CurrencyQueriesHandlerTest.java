package com.example.demo.currency.internal.queries;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.example.demo.currency.CurrencyQueryInput;
import com.example.demo.currency.CurrencyView;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Unit test for {@link CurrencyQueriesHandler}: it filters the list served by {@link CurrencyDetailCache} by
 * active / base / sales (or returns all). The cache boundary itself — full-enum padding and caching — is covered
 * by {@code CurrencyDetailCacheTest}, and eviction by {@code CurrencyCacheEvictionListenerTest}.
 */
@ExtendWith(MockitoExtension.class)
class CurrencyQueriesHandlerTest {

    @Mock
    CurrencyDetailCache cache;

    private CurrencyQueriesHandler handler() {
        return new CurrencyQueriesHandler(cache);
    }

    private static CurrencyView.Detail detail(Currency code, boolean active, boolean base, boolean sales) {
        return new CurrencyView.Detail(code, active, base, sales, base ? BigDecimal.ONE : null, base ? code : null, null);
    }

    @Test
    void returnsEveryCurrencyWhenUnfiltered() {
        when(cache.details()).thenReturn(List.of(
                detail(Currency.EUR, true, true, false),
                detail(Currency.USD, true, false, true),
                detail(Currency.GBP, false, false, false)));

        List<CurrencyView> all = handler().getAllCurrencies(CurrencyQueryInput.builder().build());
        List<CurrencyView> alsoAll = handler().getAllCurrencies(null); // null input == unfiltered

        assertThat(all).extracting(CurrencyView::code)
                .containsExactly(Currency.EUR, Currency.USD, Currency.GBP);
        assertThat(alsoAll).hasSize(3);
    }

    @Test
    void filtersBySales() {
        when(cache.details()).thenReturn(List.of(
                detail(Currency.EUR, true, true, false),
                detail(Currency.USD, true, false, true)));

        List<CurrencyView> sales = handler().getAllCurrencies(CurrencyQueryInput.builder().sales(true).build());

        assertThat(sales).extracting(CurrencyView::code).containsExactly(Currency.USD);
    }

    @Test
    void filtersByBase() {
        when(cache.details()).thenReturn(List.of(
                detail(Currency.EUR, true, true, false),
                detail(Currency.USD, true, false, true)));

        List<CurrencyView> base = handler().getAllCurrencies(CurrencyQueryInput.builder().base(true).build());

        assertThat(base).extracting(CurrencyView::code).containsExactly(Currency.EUR);
    }

    @Test
    void filtersByActive() {
        when(cache.details()).thenReturn(List.of(
                detail(Currency.EUR, true, true, false),
                detail(Currency.GBP, false, false, false)));

        List<CurrencyView> active = handler().getAllCurrencies(CurrencyQueryInput.builder().active(true).build());

        assertThat(active).extracting(CurrencyView::code).containsExactly(Currency.EUR);
    }

    // ── resolveSalesCurrency ─────────────────────────────────────────────────────────────────────────

    private void stubCatalog() {
        when(cache.details()).thenReturn(List.of(
                detail(Currency.EUR, true, true, false),   // base, not sold
                detail(Currency.USD, true, false, true),   // active sales
                detail(Currency.GBP, false, false, false), // inactive
                detail(Currency.EGP, true, false, false))); // active, not sales
    }

    @Test
    void resolveKeepsAnActiveSalesCurrency() {
        stubCatalog();
        assertThat(handler().resolveSalesCurrency("USD")).isEqualTo(Currency.USD);
        assertThat(handler().resolveSalesCurrency("usd")).isEqualTo(Currency.USD); // code is case-insensitive
    }

    @Test
    void resolveFallsBackToBaseWhenRequestedIsNotSold() {
        stubCatalog();
        assertThat(handler().resolveSalesCurrency("EGP")).isEqualTo(Currency.EUR); // active but not sales
        assertThat(handler().resolveSalesCurrency("GBP")).isEqualTo(Currency.EUR); // inactive
    }

    @Test
    void resolveFallsBackToBaseWhenRequestedIsMissingOrUnknown() {
        stubCatalog();
        assertThat(handler().resolveSalesCurrency(null)).isEqualTo(Currency.EUR);
        assertThat(handler().resolveSalesCurrency("")).isEqualTo(Currency.EUR);
        assertThat(handler().resolveSalesCurrency("ZZZ")).isEqualTo(Currency.EUR); // not a supported code
    }
}
