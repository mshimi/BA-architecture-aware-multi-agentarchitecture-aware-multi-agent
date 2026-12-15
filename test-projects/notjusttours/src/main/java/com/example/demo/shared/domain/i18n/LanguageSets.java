package com.example.demo.shared.domain.i18n;

import com.example.demo.language.Language;
import com.example.demo.language.LanguageQueries;
import com.example.demo.language.LanguageView;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;

/**
 * Resolves the live set of languages enabled for a {@link LanguageScope} via the {@code language}
 * module's {@link LanguageQueries}. Shared by the dynamic i18n constraint validators.
 *
 * <p>Returns {@link Optional#empty()} when the language module is not on the context (e.g. an isolated
 * unit test), so each constraint can apply its own fallback.
 */
final class LanguageSets {

    private LanguageSets() {
    }

    static Optional<Set<Language>> active(ObjectProvider<LanguageQueries> provider, LanguageScope scope) {
        LanguageQueries queries = provider == null ? null : provider.getIfAvailable();
        if (queries == null) {
            return Optional.empty();
        }
        return Optional.of(queries.getAllLanguages(scope.toFilter()).stream()
                .map(LanguageView::code)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(Language.class))));
    }
}
