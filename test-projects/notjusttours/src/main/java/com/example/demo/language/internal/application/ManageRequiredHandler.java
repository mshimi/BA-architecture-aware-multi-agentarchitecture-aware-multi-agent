package com.example.demo.language.internal.application;

import com.example.demo.language.LanguageCommands;
import com.example.demo.language.ManageRequiredUseCase;
import com.example.demo.language.internal.domain.AppLanguage;
import com.example.demo.language.internal.domain.AppLanguageRepository;
import com.example.demo.shared.annotations.UseCase;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implements {@link ManageRequiredUseCase}: loads the language and applies the requested required /
 * not-required change, persisting it (which publishes the domain event). The aggregate enforces the
 * invariant, throwing {@link IllegalStateException} when the change is not allowed in the current state.
 */
@UseCase
class ManageRequiredHandler implements ManageRequiredUseCase {

    private final AppLanguageRepository repository;

    ManageRequiredHandler(AppLanguageRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public void execute(LanguageCommands.RequiredCommand command) {
        AppLanguage language = repository.findByCode(command.code())
                .orElseThrow(() -> new IllegalArgumentException("No language registered for code " + command.code()));

        switch (command) {
            case LanguageCommands.MarkRequired ignored -> language.markRequired();
            case LanguageCommands.UnmarkRequired ignored -> language.unmarkRequired();
        }

        repository.save(language);
    }
}
