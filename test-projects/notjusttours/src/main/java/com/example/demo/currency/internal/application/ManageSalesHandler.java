package com.example.demo.currency.internal.application;

import com.example.demo.currency.ManageSalesUseCase;
import com.example.demo.currency.internal.domain.CurrencyCatalog;
import com.example.demo.currency.internal.domain.CurrencyCatalogRepository;
import com.example.demo.shared.annotations.UseCase;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implements {@link ManageSalesUseCase}: loads the catalog and applies the requested sales
 * enable / disable, saving the change (which publishes the corresponding event).
 */
@UseCase
class ManageSalesHandler implements ManageSalesUseCase {

    private final CurrencyCatalogRepository repository;

    ManageSalesHandler(CurrencyCatalogRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public void execute(Command command) {
        CurrencyCatalog catalog = repository.load();

        switch (command) {
            case Enable enable -> catalog.enableForSales(enable.code());
            case Disable disable -> catalog.disableForSales(disable.code());
        }

        repository.save(catalog);
    }
}