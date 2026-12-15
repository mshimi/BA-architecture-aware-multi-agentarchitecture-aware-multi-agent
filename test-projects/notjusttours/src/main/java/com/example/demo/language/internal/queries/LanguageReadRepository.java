package com.example.demo.language.internal.queries;

import com.example.demo.language.Language;
import com.example.demo.language.LanguageView;
import com.example.demo.language.internal.domain.AppLanguage;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/**
 * Read-only Spring Data repository for the language query side. Separate from the command-side
 * {@code LanguageJPARepository} (CQRS) and exposes only a projection into the {@link LanguageView}
 * read model — no save / delete. Package-private: used only by {@link LanguageQueriesHandler}.
 */
interface LanguageReadRepository extends Repository<AppLanguage, Language> {

    /** Projects every language straight into a {@link LanguageView.Detail}, ordered by sort order. */
    @Query("select new com.example.demo.language.LanguageView$Detail("
            + "l.code, l.enabledForWeb, l.enabledForService, coalesce(l.required, false), l.sortOrder) "
            + "from AppLanguage l order by l.sortOrder")
    List<LanguageView.Detail> findAllDetails();
}
