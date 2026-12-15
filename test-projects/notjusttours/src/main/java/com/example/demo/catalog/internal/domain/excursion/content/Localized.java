package com.example.demo.catalog.internal.domain.excursion.content;

import com.example.demo.language.Language;
import java.util.Set;

/**
 * A content element that can report the set of languages it is fully translated in. Implemented by the
 * {@link ExcursionContent} parts so the content can compute which languages are complete across all of them.
 */
interface Localized {

    /** The languages this element is fully translated in. */
    Set<Language> getLanguages();
}