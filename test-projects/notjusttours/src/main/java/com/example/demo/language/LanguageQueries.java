package com.example.demo.language;

import java.util.List;

/**
 * Query (read) side of the {@code language} model — the CQRS counterpart to the
 * {@code AppLanguageRepository} command port. Returns {@link LanguageView} read models rather than
 * the write-side aggregate. An implementation lives under {@code internal/queries}.
 */
public interface LanguageQueries {

    /**
     * Returns the languages matching the given filter (by service / web activation, or all).
     *
     * <p><strong>Contract note:</strong> the underlying cache pads the result with every
     * {@link Language} enum value — an <em>unfiltered</em> query (no flags set) therefore includes
     * languages that were never registered, returned as disabled defaults. "All languages" means the
     * whole vocabulary, not "all rows"; callers wanting only platform-enabled languages must filter
     * by scope.
     *
     * @param input the activation filter — see {@link LanguageQueryInput}
     */
    List<LanguageView> getAllLanguages(LanguageQueryInput input);
}