package com.example.demo.language.internal.domain;

import com.example.demo.language.Language;
import java.util.Optional;

/**
 * Domain repository (port) for the {@link AppLanguage} aggregate.
 *
 * <p>Deliberately framework-agnostic: it does <em>not</em> extend any Spring Data interface so the
 * domain stays free of persistence concerns. An adapter under {@code internal/infrastructure}
 * implements this port, typically by delegating to a Spring Data JPA repository.
 */
public interface AppLanguageRepository {

    /**
     * Looks up a language by its identity.
     *
     * @return the aggregate, or {@link Optional#empty()} if no language is registered for the code
     */
    Optional<AppLanguage> findByCode(Language code);

    /**
     * Persists the aggregate, publishing any domain events it has registered.
     *
     * @return the saved aggregate
     */
    AppLanguage save(AppLanguage language);
}