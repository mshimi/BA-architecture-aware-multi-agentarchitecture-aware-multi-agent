package com.example.demo.language.internal.infrastructure;

import com.example.demo.language.Language;
import com.example.demo.language.internal.domain.AppLanguage;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository for {@link AppLanguage}. Package-private: it is an implementation
 * detail used only by {@link AppLanguageRepositoryAdapter}, so the rest of the module talks to the
 * {@code AppLanguageRepository} domain port instead.
 */
interface LanguageJPARepository extends JpaRepository<AppLanguage, Language> {
}
