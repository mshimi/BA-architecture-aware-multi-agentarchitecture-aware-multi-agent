package com.example.demo.currency.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.currency.CurrencyException;
import com.example.demo.currency.ManageSalesUseCase;
import com.example.demo.currency.internal.domain.CurrencyCatalog;
import com.example.demo.currency.internal.domain.CurrencyCatalogRepository;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ManageSalesHandlerTest {

    @Mock
    CurrencyCatalogRepository repository;

    /** A catalog with EUR base and an active, rated USD (eligible for sales). */
    private static CurrencyCatalog catalogWithActiveUsd() {
        CurrencyCatalog catalog = CurrencyCatalog.reconstitute(List.of());
        catalog.register(Currency.EUR);
        catalog.designateBase(Currency.EUR);
        catalog.register(Currency.USD);
        catalog.setExchangeRate(Currency.USD, new BigDecimal("1.08"));
        catalog.activate(Currency.USD);
        return catalog;
    }

    @Test
    void enablesSalesAndSaves() {
        CurrencyCatalog catalog = catalogWithActiveUsd();
        when(repository.load()).thenReturn(catalog);
        ManageSalesHandler handler = new ManageSalesHandler(repository);

        handler.execute(new ManageSalesUseCase.Enable(Currency.USD));

        assertThat(catalog.find(Currency.USD).orElseThrow().isSales()).isTrue();
        verify(repository).save(catalog);
    }

    @Test
    void disablesSalesAndSaves() {
        CurrencyCatalog catalog = catalogWithActiveUsd();
        catalog.enableForSales(Currency.USD);
        when(repository.load()).thenReturn(catalog);
        ManageSalesHandler handler = new ManageSalesHandler(repository);

        handler.execute(new ManageSalesUseCase.Disable(Currency.USD));

        assertThat(catalog.find(Currency.USD).orElseThrow().isSales()).isFalse();
        verify(repository).save(catalog);
    }

    @Test
    void refusesEnablingSalesForInactiveCurrencyAndDoesNotSave() {
        CurrencyCatalog catalog = CurrencyCatalog.reconstitute(List.of());
        catalog.register(Currency.EUR);
        catalog.designateBase(Currency.EUR);
        catalog.register(Currency.USD); // registered but inactive, no rate
        when(repository.load()).thenReturn(catalog);
        ManageSalesHandler handler = new ManageSalesHandler(repository);

        assertThatThrownBy(() -> handler.execute(new ManageSalesUseCase.Enable(Currency.USD)))
                .isInstanceOf(CurrencyException.CurrencyNotActive.class);

        verify(repository, never()).save(any());
    }
}