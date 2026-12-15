package com.example.demo.catalog.internal.domain.excursion.publication;

import com.example.demo.language.Language;
import java.util.ArrayList;
import java.util.List;

/**
 * The single place that holds the publish-readiness <em>rules</em> and collects the result — the checklist
 * engine an excursion is validated against before it may go live. It carries the tunable constants (the minimum
 * gallery-image count, the languages content must be complete in), an {@link #require} accumulator that every
 * {@link PublishReadiness} component reports into, and produces the final {@link ReadinessReport}.
 *
 * <p>Not persisted and not shared: one instance is created per evaluation (see {@code Excursion.readinessReport()}),
 * passed to each component, then discarded. To change what "ready to publish" means, change the constants here or
 * a component's {@code checkReadiness} — nothing else needs to move.
 */
public final class PublishReadinessChecker {

    /** Minimum number of gallery images an excursion must have before it can be published. */
    public static final int MIN_GALLERY_IMAGES = 3;

    /**
     * The default languages an excursion's editorial content must be complete in before it can be published —
     * a field counts as present only when it is translated into <em>every</em> required language. The live list
     * is configurable ({@code app.catalog.publication.required-languages}); this constant is the fallback.
     */
    public static final List<Language> REQUIRED_LANGUAGES = List.of(Language.ENGLISH);

    private final List<Language> requiredLanguages;
    private final List<PublishRequirement> missing = new ArrayList<>();

    /** A checker with the default (English-only) language requirement. */
    public PublishReadinessChecker() {
        this(REQUIRED_LANGUAGES);
    }

    /** A checker requiring content completeness in the given languages (the configured per-market set). */
    public PublishReadinessChecker(List<Language> requiredLanguages) {
        this.requiredLanguages = requiredLanguages == null || requiredLanguages.isEmpty()
                ? REQUIRED_LANGUAGES : List.copyOf(requiredLanguages);
    }

    /** The minimum number of gallery images required to publish (see {@link #MIN_GALLERY_IMAGES}). */
    public int minGalleryImages() {
        return MIN_GALLERY_IMAGES;
    }

    /** The languages content must be complete in to publish. */
    public List<Language> requiredLanguages() {
        return requiredLanguages;
    }

    /** Record {@code requirement} as unmet unless {@code satisfied}. */
    public void require(boolean satisfied, PublishRequirement requirement) {
        if (!satisfied) {
            missing.add(requirement);
        }
    }

    /** The checklist result gathered so far — the requirements still missing (empty ⇒ ready to publish). */
    public ReadinessReport report() {
        return new ReadinessReport(missing);
    }
}
