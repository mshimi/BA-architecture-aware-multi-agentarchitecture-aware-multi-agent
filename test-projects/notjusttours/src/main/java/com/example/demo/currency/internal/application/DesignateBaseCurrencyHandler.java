package com.example.demo.currency.internal.application;

import com.example.demo.currency.DesignateBaseCurrencyUseCase;
import com.example.demo.currency.internal.domain.CurrencyCatalog;
import com.example.demo.currency.internal.domain.CurrencyCatalogRepository;
import com.example.demo.shared.annotations.UseCase;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implements {@link DesignateBaseCurrencyUseCase}: loads the catalog and designates the new base
 * currency, applying any replacement rates in the same commit, and saves the change. Members with a
 * replacement rate swap quotes seamlessly (publishing {@code ExchangeRateUpdated}); members without
 * one lose their rate, sales flag and active state ({@code DisabledForSales} + {@code Deactivated}),
 * alongside the {@code BaseChanged} event itself.
 */
@UseCase
class DesignateBaseCurrencyHandler implements DesignateBaseCurrencyUseCase {

    private final CurrencyCatalogRepository repository;

    DesignateBaseCurrencyHandler(CurrencyCatalogRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public void execute(Command command) {
        CurrencyCatalog catalog = repository.load();
        catalog.designateBase(command.code(), command.newRates());
        repository.save(catalog);
    }
}