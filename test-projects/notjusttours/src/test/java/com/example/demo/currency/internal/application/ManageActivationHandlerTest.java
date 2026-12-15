package com.example.demo.currency.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.currency.CurrencyException;
import com.example.demo.currency.ManageActivationUseCase;
import com.example.demo.currency.internal.domain.CurrencyCatalog;
import com.example.demo.currency.internal.domain.CurrencyCatalogRepository;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ManageActivationHandlerTest {

    @Mock
    CurrencyCatalogRepository repository;

    /** A catalog with EUR as base and a registered USD carrying a rate (so it can be activated). */
    private static CurrencyCatalog catalogWithRatedUsd() {
        CurrencyCatalog catalog = CurrencyCatalog.reconstitute(List.of());
        catalog.register(Currency.EUR);
        catalog.designateBase(Currency.EUR);
        catalog.register(Currency.USD);
        catalog.setExchangeRate(Currency.USD, new BigDecimal("1.08"));
        return catalog;
    }

    @Test
    void activatesCurrencyAndSaves() {
        CurrencyCatalog catalog = catalogWithRatedUsd();
        when(repository.load()).thenReturn(catalog);
        ManageActivationHandler handler = new ManageActivationHandler(repository);

        handler.execute(new ManageActivationUseCase.Activate(Currency.USD));

        assertThat(catalog.find(Currency.USD).orElseThrow().isActive()).isTrue();
        verify(repository).save(catalog);
    }

    @Test
    void deactivatesCurrencyAndSaves() {
        CurrencyCatalog catalog = catalogWithRatedUsd();
        catalog.activate(Currency.USD);
        when(repository.load()).thenReturn(catalog);
        ManageActivationHandler handler = new ManageActivationHandler(repository);

        handler.execute(new ManageActivationUseCase.Deactivate(Currency.USD));

        assertThat(catalog.find(Currency.USD).orElseThrow().isActive()).isFalse();
        verify(repository).save(catalog);
    }

    @Test
    void refusesDeactivatingBaseAndDoesNotSave() {
        CurrencyCatalog catalog = catalogWithRatedUsd();
        when(repository.load()).thenReturn(catalog);
        ManageActivationHandler handler = new ManageActivationHandler(repository);

        assertThatThrownBy(() -> handler.execute(new ManageActivationUseCase.Deactivate(Currency.EUR)))
                .isInstanceOf(CurrencyException.BaseCurrencyCannotBeDeactivated.class);

        verify(repository, never()).save(any());
    }
}