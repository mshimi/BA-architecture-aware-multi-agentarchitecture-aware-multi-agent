package com.example.demo.language.internal.application;

import com.example.demo.language.LanguageCommands;
import com.example.demo.language.ManageWebActivationUseCase;
import com.example.demo.language.internal.domain.AppLanguage;
import com.example.demo.language.internal.domain.AppLanguageRepository;
import com.example.demo.shared.annotations.UseCase;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implements {@link ManageWebActivationUseCase}: loads the language and applies the requested web
 * activation / deactivation, persisting the change (which publishes domain events).
 */
@UseCase
class ManageWebActivationHandler implements ManageWebActivationUseCase {

    private final AppLanguageRepository repository;

    ManageWebActivationHandler(AppLanguageRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public void execute(LanguageCommands.WebCommand command) {
        AppLanguage language = repository.findByCode(command.code())
                .orElseThrow(() -> new IllegalArgumentException("No language registered for code " + command.code()));

        switch (command) {
            case LanguageCommands.WebActivation ignored -> language.activateForWeb();
            case LanguageCommands.WebDeactivation ignored -> language.deactivateWeb();
        }

        repository.save(language);
    }
}