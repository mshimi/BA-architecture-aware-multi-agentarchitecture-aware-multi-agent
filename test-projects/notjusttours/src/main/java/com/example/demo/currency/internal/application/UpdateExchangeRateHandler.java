package com.example.demo.currency.internal.application;

import com.example.demo.currency.UpdateExchangeRateUseCase;
import com.example.demo.currency.internal.domain.CurrencyCatalog;
import com.example.demo.currency.internal.domain.CurrencyCatalogRepository;
import com.example.demo.shared.annotations.UseCase;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implements {@link UpdateExchangeRateUseCase}: loads the catalog and sets the currency's rate
 * against the current base, saving the change (which publishes the {@code ExchangeRateUpdated}
 * event). The rate is quoted against — and stored with — whatever currency is base at the time.
 */
@UseCase
class UpdateExchangeRateHandler implements UpdateExchangeRateUseCase {

    private final CurrencyCatalogRepository repository;

    UpdateExchangeRateHandler(CurrencyCatalogRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public void execute(Command command) {
        CurrencyCatalog catalog = repository.load();
        catalog.setExchangeRate(command.code(), command.rateToBase());
        repository.save(catalog);
    }
}