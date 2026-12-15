package com.example.demo.language.internal.queries;

import com.example.demo.language.Language;
import com.example.demo.language.LanguageAdminQueries;
import com.example.demo.language.LanguageView;
import com.example.demo.shared.annotations.Queries;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Read-side handler implementing {@link LanguageAdminQueries} for the admin language-management screen.
 *
 * <p>Reads the {@code languages} table directly through {@link LanguageReadRepository} on every call — no
 * cache, unlike {@link LanguageQueriesHandler}. The admin must see exactly what is (and isn't) persisted,
 * with no lag after a registration or activation change.
 */
@Queries
class LanguageAdminQueriesHandler implements LanguageAdminQueries {

    private final LanguageReadRepository repository;

    LanguageAdminQueriesHandler(LanguageReadRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<LanguageView.Detail> getAllInDb() {
        return List.copyOf(repository.findAllDetails());
    }

    @Override
    public List<Language> getRegisterable() {
        Set<Language> persisted = EnumSet.noneOf(Language.class);
        repository.findAllDetails().forEach(detail -> persisted.add(detail.code()));

        List<Language> registerable = new ArrayList<>();
        for (Language code : Language.values()) {
            if (!persisted.contains(code)) {
                registerable.add(code);
            }
        }
        return List.copyOf(registerable);
    }
}