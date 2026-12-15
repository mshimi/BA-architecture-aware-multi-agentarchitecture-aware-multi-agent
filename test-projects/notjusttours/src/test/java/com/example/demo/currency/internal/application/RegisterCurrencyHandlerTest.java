package com.example.demo.currency.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.currency.RegisterCurrencyUseCase;
import com.example.demo.currency.internal.domain.CurrencyCatalog;
import com.example.demo.currency.internal.domain.CurrencyCatalogRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RegisterCurrencyHandlerTest {

    @Mock
    CurrencyCatalogRepository repository;

    @Test
    void registersCurrencyAndSaves() {
        CurrencyCatalog catalog = CurrencyCatalog.reconstitute(List.of());
        when(repository.load()).thenReturn(catalog);
        RegisterCurrencyHandler handler = new RegisterCurrencyHandler(repository);

        handler.execute(new RegisterCurrencyUseCase.Command(Currency.USD));

        assertThat(catalog.find(Currency.USD)).isPresent();
        verify(repository).save(catalog);
    }
}