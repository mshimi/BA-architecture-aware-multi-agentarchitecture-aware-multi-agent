package com.example.demo.language.internal.infrastructure;

import com.example.demo.language.Language;
import com.example.demo.language.internal.domain.AppLanguage;
import com.example.demo.language.internal.domain.AppLanguageRepository;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/**
 * Persistence adapter implementing the {@link AppLanguageRepository} domain port by delegating to
 * the Spring Data {@link LanguageJPARepository}. This is the only place the JPA repository is used,
 * keeping the domain free of any Spring Data coupling.
 */
@Repository
class AppLanguageRepositoryAdapter implements AppLanguageRepository {

    private final LanguageJPARepository jpa;

    AppLanguageRepositoryAdapter(LanguageJPARepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<AppLanguage> findByCode(Language code) {
        return jpa.findById(code);
    }

    @Override
    public AppLanguage save(AppLanguage language) {
        return jpa.save(language);
    }
}
