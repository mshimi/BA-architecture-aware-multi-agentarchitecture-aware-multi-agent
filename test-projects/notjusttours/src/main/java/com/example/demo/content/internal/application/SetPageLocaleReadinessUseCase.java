package com.example.demo.content.internal.application;

import com.example.demo.content.internal.domain.PageLocaleReadiness;
import com.example.demo.content.internal.domain.PageLocaleReadinessRepository;
import com.example.demo.content.internal.domain.pages.PageDefaults;
import com.example.demo.content.internal.domain.pages.UnknownPageException;
import com.example.demo.language.Language;
import com.example.demo.shared.annotations.UseCase;
import java.util.Set;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Replaces a static page's locale-readiness flags (SEO batch 3, option 3). The key must name a registered
 * {@link PageDefaults page} — the same guard the content save has, so a typo can never create a junk row.
 * English is implied and dropped if passed. Unlike excursions there is no structural completeness to check:
 * page sections fall back per-field, so readiness here is purely the owner's editorial judgment.
 */
@UseCase
public class SetPageLocaleReadinessUseCase {

    private final PageLocaleReadinessRepository readiness;

    SetPageLocaleReadinessUseCase(PageLocaleReadinessRepository readiness) {
        this.readiness = readiness;
    }

    /** Replace the page's ready locales wholesale (creating the row on first set). */
    @Transactional
    public void replace(String pageKey, Set<Language> locales, UUID updatedBy) {
        if (!PageDefaults.isRegistered(pageKey)) {
            throw new UnknownPageException(pageKey);
        }
        PageLocaleReadiness row = readiness.findByKey(pageKey).orElse(null);
        if (row == null) {
            readiness.save(PageLocaleReadiness.of(pageKey, locales, updatedBy));
        } else {
            row.replaceLocales(locales, updatedBy);
            readiness.save(row);
        }
    }
}
