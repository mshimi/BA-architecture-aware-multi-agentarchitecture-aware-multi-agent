package com.example.demo.language;

import java.util.List;

/**
 * Admin (back-office) read side of the {@code language} model — the queries behind the language
 * management screen at {@code /admin/platform/languages}.
 *
 * <p>Distinct from {@link LanguageQueries}, which serves the hot public path from an in-memory cache and
 * pads the result with <em>every</em> supported {@link Language} (defaulting the ones with no row). The
 * admin must instead see the database exactly as it is — only the languages actually registered, read
 * fresh on every call so a change shows immediately — hence a separate, uncached port. An implementation
 * lives under {@code internal/queries}.
 */
public interface LanguageAdminQueries {

    /**
     * The languages actually persisted in the database, read straight from it (uncached) and ordered by
     * sort order. Unlike {@link LanguageQueries#getAllLanguages}, absent languages are <em>not</em>
     * padded in — the list is exactly the registered rows.
     */
    List<LanguageView.Detail> getAllInDb();

    /**
     * The supported {@link Language}s not yet registered in the database — the candidates an admin can
     * add via {@link RegisterLanguageUseCase}.
     */
    List<Language> getRegisterable();
}