package com.example.demo.language.internal.application;

import com.example.demo.language.LanguageCommands;
import com.example.demo.language.RegisterLanguageUseCase;
import com.example.demo.language.internal.domain.AppLanguage;
import com.example.demo.language.internal.domain.AppLanguageRepository;
import com.example.demo.language.internal.domain.LanguageAlreadyRegistered;
import com.example.demo.shared.annotations.UseCase;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implements {@link RegisterLanguageUseCase}: builds a new {@link AppLanguage} via the aggregate's
 * factory and persists it, publishing the registered domain event on save.
 */
@UseCase
class RegisterLanguageHandler implements RegisterLanguageUseCase {

    private final AppLanguageRepository repository;

    RegisterLanguageHandler(AppLanguageRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public void execute(LanguageCommands.LanguageRegistration command) {
        // Registration is create-only. The @Id is the enum, so it is never null and Spring Data therefore treats a
        // freshly built aggregate as *not new* and merges: re-posting an already-registered code UPDATED the live
        // row back to the factory defaults — enabledForWeb=false, required=false, createdAt and sortOrder reset.
        // A live storefront language silently disappeared from the switcher, and because only Registered is emitted
        // (never DisabledForWeb) no consumer could tell. The admin UI's /registerable list makes that unlikely, but
        // the API must not depend on its caller being careful.
        if (repository.findByCode(command.code()).isPresent()) {
            throw new LanguageAlreadyRegistered(command.code());
        }
        AppLanguage language = AppLanguage.register(command.code(), command.sortOrder(), command.createdBy());
        repository.save(language);
    }

}