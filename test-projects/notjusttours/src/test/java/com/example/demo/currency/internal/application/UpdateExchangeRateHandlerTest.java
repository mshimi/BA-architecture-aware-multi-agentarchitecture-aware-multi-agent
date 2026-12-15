package com.example.demo.currency.internal.application;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.currency.CurrencyException;
import com.example.demo.currency.UpdateExchangeRateUseCase;
import com.example.demo.currency.internal.domain.CurrencyCatalog;
import com.example.demo.currency.internal.domain.CurrencyCatalogRepository;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UpdateExchangeRateHandlerTest {

    @Mock
    CurrencyCatalogRepository repository;

    @Test
    void setsExchangeRateAndSaves() {
        CurrencyCatalog catalog = CurrencyCatalog.reconstitute(List.of());
        catalog.register(Currency.EUR);
        catalog.designateBase(Currency.EUR);
        catalog.register(Currency.USD);
        when(repository.load()).thenReturn(catalog);
        UpdateExchangeRateHandler handler = new UpdateExchangeRateHandler(repository);

        handler.execute(new UpdateExchangeRateUseCase.Command(Currency.USD, new BigDecimal("1.08")));

        // a rate is now present, so USD can be activated (which requires one) — proves the rate was set
        assertThatCode(() -> catalog.activate(Currency.USD)).doesNotThrowAnyException();
        verify(repository).save(catalog);
    }

    @Test
    void rejectsRateBeforeBaseDesignatedAndDoesNotSave() {
        CurrencyCatalog catalog = CurrencyCatalog.reconstitute(List.of());
        catalog.register(Currency.USD);
        when(repository.load()).thenReturn(catalog);
        UpdateExchangeRateHandler handler = new UpdateExchangeRateHandler(repository);

        assertThatThrownBy(() ->
                handler.execute(new UpdateExchangeRateUseCase.Command(Currency.USD, new BigDecimal("1.08"))))
                .isInstanceOf(CurrencyException.NoBaseCurrencyDesignated.class);

        verify(repository, never()).save(any());
    }

    @Test
    void rejectsRateOnBaseCurrencyAndDoesNotSave() {
        CurrencyCatalog catalog = CurrencyCatalog.reconstitute(List.of());
        catalog.register(Currency.EUR);
        catalog.designateBase(Currency.EUR);
        when(repository.load()).thenReturn(catalog);
        UpdateExchangeRateHandler handler = new UpdateExchangeRateHandler(repository);

        assertThatThrownBy(() ->
                handler.execute(new UpdateExchangeRateUseCase.Command(Currency.EUR, new BigDecimal("1.08"))))
                .isInstanceOf(CurrencyException.BaseCurrencyRateIsFixed.class);

        verify(repository, never()).save(any());
    }
}