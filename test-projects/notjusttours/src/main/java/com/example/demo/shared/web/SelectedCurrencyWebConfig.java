package com.example.demo.shared.web;

import com.example.demo.currency.CurrencyQueries;
import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Registers the {@link SelectedCurrencyArgumentResolver} so any controller can inject the visitor's display
 * {@link com.example.demo.shared.domain.money.Currency} from the {@code currency} cookie via
 * {@link SelectedCurrency @SelectedCurrency}. Injects {@link CurrencyQueries} for the active-sales validation and
 * default fallback.
 */
@Configuration
class SelectedCurrencyWebConfig implements WebMvcConfigurer {

    private final CurrencyQueries currencies;

    SelectedCurrencyWebConfig(CurrencyQueries currencies) {
        this.currencies = currencies;
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new SelectedCurrencyArgumentResolver(currencies));
    }
}