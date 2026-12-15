package com.example.demo.language.internal.application;

import com.example.demo.language.LanguageCommands;
import com.example.demo.language.ManageServiceActivationUseCase;
import com.example.demo.language.internal.domain.AppLanguage;
import com.example.demo.language.internal.domain.AppLanguageRepository;
import com.example.demo.shared.annotations.UseCase;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implements {@link ManageServiceActivationUseCase}: loads the language and applies the requested
 * service-side activation / deactivation, persisting the change (which publishes domain events).
 */
@UseCase
class ManageServiceActivationHandler implements ManageServiceActivationUseCase {

    private final AppLanguageRepository repository;

    ManageServiceActivationHandler(AppLanguageRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public void execute(LanguageCommands.ServiceCommand command) {
        AppLanguage language = repository.findByCode(command.code())
                .orElseThrow(() -> new IllegalArgumentException("No language registered for code " + command.code()));

        switch (command) {
            case LanguageCommands.ServiceActivation ignored -> language.activateForService();
            case LanguageCommands.ServiceDeactivation ignored -> language.deactivateService();
        }

        repository.save(language);
    }
}