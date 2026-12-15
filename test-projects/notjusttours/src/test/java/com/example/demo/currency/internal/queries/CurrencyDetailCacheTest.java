package com.example.demo.currency.internal.queries;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.example.demo.currency.CurrencyView;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Unit test for {@link CurrencyDetailCache#details()}: it returns every {@link Currency} — persisted rows merged
 * over enum defaults — so the cached list is always complete. (The {@code @Cacheable} caching itself is a Spring
 * proxy concern, exercised via the integration suite; here the method is called directly.)
 */
@ExtendWith(MockitoExtension.class)
class CurrencyDetailCacheTest {

    @Mock
    CurrencyReadRepository repository;

    private static CurrencyView.Detail detail(Currency code, boolean active, boolean base, boolean sales) {
        return new CurrencyView.Detail(code, active, base, sales, base ? BigDecimal.ONE : null, base ? code : null, null);
    }

    @Test
    void returnsEveryCurrencyWithPersistedRowsOverDefaults() {
        when(repository.findAllDetails()).thenReturn(List.of(
                detail(Currency.EUR, true, true, false),
                detail(Currency.USD, true, false, true)));

        List<CurrencyView.Detail> all = new CurrencyDetailCache(repository).details();

        assertThat(all).extracting(CurrencyView.Detail::code).containsExactlyInAnyOrder(Currency.values());

        CurrencyView.Detail eur = all.stream().filter(d -> d.code() == Currency.EUR).findFirst().orElseThrow();
        assertThat(eur.base()).isTrue();
        assertThat(eur.rateToBase()).isEqualByComparingTo("1");
    }

    @Test
    void unregisteredCurrenciesAppearWithInactiveDefaults() {
        when(repository.findAllDetails()).thenReturn(List.of(detail(Currency.EUR, true, true, false)));

        List<CurrencyView.Detail> all = new CurrencyDetailCache(repository).details();

        CurrencyView.Detail gbp = all.stream().filter(d -> d.code() == Currency.GBP).findFirst().orElseThrow();
        assertThat(gbp.active()).isFalse();
        assertThat(gbp.base()).isFalse();
        assertThat(gbp.sales()).isFalse();
        assertThat(gbp.rateToBase()).isNull();
    }
}
