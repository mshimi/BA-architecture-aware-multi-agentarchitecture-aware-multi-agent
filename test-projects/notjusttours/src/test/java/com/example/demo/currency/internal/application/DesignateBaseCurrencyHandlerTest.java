package com.example.demo.currency.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.currency.DesignateBaseCurrencyUseCase;
import com.example.demo.currency.internal.domain.AppCurrency;
import com.example.demo.currency.internal.domain.CurrencyCatalog;
import com.example.demo.currency.internal.domain.CurrencyCatalogRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DesignateBaseCurrencyHandlerTest {

    @Mock
    CurrencyCatalogRepository repository;

    @Test
    void designatesBaseAndSaves() {
        CurrencyCatalog catalog = CurrencyCatalog.reconstitute(List.of());
        catalog.register(Currency.EUR);
        when(repository.load()).thenReturn(catalog);
        DesignateBaseCurrencyHandler handler = new DesignateBaseCurrencyHandler(repository);

        handler.execute(new DesignateBaseCurrencyUseCase.Command(Currency.EUR));

        assertThat(catalog.base().map(AppCurrency::code)).contains(Currency.EUR);
        verify(repository).save(catalog);
    }

    @Test
    void rejectsUnregisteredCurrencyAndDoesNotSave() {
        CurrencyCatalog catalog = CurrencyCatalog.reconstitute(List.of());
        catalog.register(Currency.EUR);
        when(repository.load()).thenReturn(catalog);
        DesignateBaseCurrencyHandler handler = new DesignateBaseCurrencyHandler(repository);

        assertThatThrownBy(() -> handler.execute(new DesignateBaseCurrencyUseCase.Command(Currency.USD)))
                .isInstanceOf(IllegalArgumentException.class);

        verify(repository, never()).save(any());
    }
}