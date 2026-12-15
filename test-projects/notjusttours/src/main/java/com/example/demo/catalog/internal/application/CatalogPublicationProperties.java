package com.example.demo.catalog.internal.application;

import com.example.demo.language.Language;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Publication tuning ({@code app.catalog.publication.*}): which languages an excursion's editorial content must
 * be complete in before it may go live. English-only by default — list more languages here as markets demand
 * full localisation before sale ({@code app.catalog.publication.required-languages=ENGLISH,GERMAN,RUSSIAN}).
 */
@ConfigurationProperties(prefix = "app.catalog.publication")
public record CatalogPublicationProperties(List<Language> requiredLanguages) {

    public CatalogPublicationProperties {
        requiredLanguages = requiredLanguages == null || requiredLanguages.isEmpty()
                ? List.of(Language.ENGLISH) : List.copyOf(requiredLanguages);
    }
}
