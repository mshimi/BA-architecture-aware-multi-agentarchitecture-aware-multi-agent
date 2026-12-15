package com.example.demo.currency.internal.application;

import com.example.demo.currency.ManageActivationUseCase;
import com.example.demo.currency.internal.domain.CurrencyCatalog;
import com.example.demo.currency.internal.domain.CurrencyCatalogRepository;
import com.example.demo.shared.annotations.UseCase;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implements {@link ManageActivationUseCase}: loads the catalog and applies the requested
 * activation / deactivation, saving the change (which publishes the corresponding event).
 */
@UseCase
class ManageActivationHandler implements ManageActivationUseCase {

    private final CurrencyCatalogRepository repository;

    ManageActivationHandler(CurrencyCatalogRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public void execute(Command command) {
        CurrencyCatalog catalog = repository.load();

        switch (command) {
            case Activate c -> catalog.activate(c.code());
            case Deactivate d -> catalog.deactivate(d.code());
        }

        repository.save(catalog);
    }
}