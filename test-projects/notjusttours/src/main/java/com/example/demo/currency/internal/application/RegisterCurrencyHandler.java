package com.example.demo.currency.internal.application;

import com.example.demo.currency.RegisterCurrencyUseCase;
import com.example.demo.currency.internal.domain.CurrencyCatalog;
import com.example.demo.currency.internal.domain.CurrencyCatalogRepository;
import com.example.demo.shared.annotations.UseCase;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implements {@link RegisterCurrencyUseCase}: loads the catalog, registers the currency (inactive,
 * non-base, non-sales), and saves — which publishes the {@code Registered} event.
 */
@UseCase
class RegisterCurrencyHandler implements RegisterCurrencyUseCase {

    private final CurrencyCatalogRepository repository;

    RegisterCurrencyHandler(CurrencyCatalogRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public void execute(Command command) {
        CurrencyCatalog catalog = repository.load();
        catalog.register(command.code());
        repository.save(catalog);
    }
}