package com.example.demo.currency.internal.queries;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.currency.CurrencyEvent;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;

/**
 * Unit test for the currency read-side cache eviction: any {@link CurrencyEvent} clears the single currency cache,
 * and a context without cache infrastructure (no manager, or a missing cache) is tolerated. Pure Mockito, no
 * Spring context (the integration suite runs with {@code spring.cache.type=none}).
 */
class CurrencyCacheEvictionListenerTest {

    @Test
    void clearsTheCurrencyCacheOnAnExchangeRateChange() {
        Cache cache = mock(Cache.class);
        CacheManager manager = mock(CacheManager.class);
        when(manager.getCache(CurrencyCaches.DETAILS)).thenReturn(cache);

        new CurrencyCacheEvictionListener(providerOf(manager))
                .on(new CurrencyEvent.ExchangeRateUpdated(Currency.USD, new BigDecimal("1.08"), Currency.EUR));

        verify(cache).clear();
    }

    @Test
    void clearsTheCurrencyCacheOnABaseChange() {
        Cache cache = mock(Cache.class);
        CacheManager manager = mock(CacheManager.class);
        when(manager.getCache(CurrencyCaches.DETAILS)).thenReturn(cache);

        new CurrencyCacheEvictionListener(providerOf(manager))
                .on(new CurrencyEvent.BaseChanged(Currency.USD, Currency.EUR));

        verify(cache).clear();
    }

    @Test
    void toleratesNoCacheManager() {
        Assertions.assertThatCode(() -> new CurrencyCacheEvictionListener(providerOf(null))
                        .on(new CurrencyEvent.Registered(Currency.EUR)))
                .doesNotThrowAnyException();
    }

    @Test
    void toleratesMissingCache() {
        CacheManager manager = mock(CacheManager.class);
        when(manager.getCache(CurrencyCaches.DETAILS)).thenReturn(null);

        Assertions.assertThatCode(() -> new CurrencyCacheEvictionListener(providerOf(manager))
                        .on(new CurrencyEvent.Activated(Currency.EUR)))
                .doesNotThrowAnyException();
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<CacheManager> providerOf(CacheManager manager) {
        ObjectProvider<CacheManager> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(manager);
        return provider;
    }
}
