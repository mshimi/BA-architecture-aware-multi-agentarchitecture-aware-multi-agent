package com.example.demo.catalog.internal.domain.excursion.content;

import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.publication.PublishReadiness;
import com.example.demo.catalog.internal.domain.excursion.publication.PublishReadinessChecker;
import com.example.demo.catalog.internal.domain.excursion.publication.PublishRequirement;
import com.example.demo.language.Language;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.NoArgsConstructor;
import lombok.With;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * The editorial (authored) content of an {@link Excursion} — the umbrella value object bundling all of its
 * text: the {@link Title}, the {@link ShortDescription}, the {@link LongDescription}, the {@link MeetingPoint},
 * the {@link Highlights}, and the {@link Itinerary}. Each leaf string is a per-language {@code Translated<…>}.
 *
 * <p>All attributes are private with no accessors. Built via the package-private {@link #builder(Title)} — the
 * {@link Title} is required and supplied at the entry point; the rest are optional. Each field is persisted as
 * its own JSON(B) document; the columns are declared by the embedding entity via {@code @AttributeOverride}.
 */
@Embeddable
@Builder(builderMethodName = "hiddenBuilder", access = AccessLevel.PACKAGE, toBuilder = true)
@With(AccessLevel.PACKAGE)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@NoArgsConstructor(access = AccessLevel.PROTECTED, force = true)

public class ExcursionContent implements Serializable, PublishReadiness {

    @JdbcTypeCode(SqlTypes.JSON)
    private Title title;

    @JdbcTypeCode(SqlTypes.JSON)
    private ShortDescription shortDescription;

    @JdbcTypeCode(SqlTypes.JSON)
    private LongDescription longDescription;

    @JdbcTypeCode(SqlTypes.JSON)
    private MeetingPoint meetingPoint;

    @JdbcTypeCode(SqlTypes.JSON)
    private Highlights highlights;

    @JdbcTypeCode(SqlTypes.JSON)
    private Itinerary itinerary;

    /**
     * The languages the content is fully translated in (the same set {@link #completedLanguages()} derives),
     * denormalized into its own JSON column so it can be read/filtered without recomputing. Kept in sync on
     * every create/edit via {@link #withComputedLanguages()}.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    private Set<Language> contentLanguages;

    /** Builder entry point — the (required) {@link Title} is supplied here; chain the optional parts, then build. */
    static ExcursionContentBuilder builder(Title title) {
        return hiddenBuilder().title(title);
    }

    // ── Editing ──────────────────────────────────────────────────────────────────────────────────────

    /**
     * Apply a (partial) {@link ContentEdit} to {@code current}, returning the new content. Each non-null field
     * of the edit sets/replaces that part (validated by its own value object). The title seeds the content when
     * {@code current} is {@code null}; every other field requires the content to already exist
     * ({@link ExcursionException.ContentNotInitialized}). The aggregate calls this and never touches the parts.
     */
    public static ExcursionContent apply(ExcursionContent current, ContentEdit edit) {
        ExcursionContent content = current;
        if (edit.title() != null) {
            Title title = Title.of(edit.title());
            content = (content == null) ? builder(title).build() : content.withTitle(title);
        }
        if (edit.shortDescription() != null) {
            content = require(content).withShortDescription(ShortDescription.of(edit.shortDescription()));
        }
        if (edit.longDescription() != null) {
            content = require(content).withLongDescription(LongDescription.of(edit.longDescription()));
        }
        if (edit.meetingPointDescription() != null) {
            content = require(content)
                    .withMeetingPoint(MeetingPoint.of(edit.meetingPointDescription(), edit.meetingPointAddress()));
        }
        if (edit.highlights() != null) {
            content = require(content).withHighlights(Highlights.of(edit.highlights()));
        }
        if (edit.itinerary() != null) {
            content = require(content).withItinerary(Itinerary.of(edit.itinerary()));
        }
        return content == null ? null : content.withComputedLanguages();
    }

    private static ExcursionContent require(ExcursionContent content) {
        if (content == null) {
            throw new ExcursionException.ContentNotInitialized();
        }
        return content;
    }

    // ── Publication readiness ────────────────────────────────────────────────────────────────────────

    /**
     * Report the content requirements that are not yet met: the title, short and long descriptions must each be
     * translated into every {@link PublishReadinessChecker#requiredLanguages() required language}, and there must
     * be at least one highlight and one itinerary step, likewise translated. The (conditionally required) meeting
     * point is checked by the aggregate via {@link #hasMeetingPointIn}, since whether it is required depends on the
     * transfer policy.
     */
    @Override
    public void checkReadiness(PublishReadinessChecker checker) {
        List<Language> required = checker.requiredLanguages();
        checker.require(hasAll(title, required), PublishRequirement.TITLE);
        checker.require(hasAll(shortDescription, required), PublishRequirement.SHORT_DESCRIPTION);
        checker.require(hasAll(longDescription, required), PublishRequirement.LONG_DESCRIPTION);
        checker.require(highlights != null && !highlights.items().isEmpty()
                && highlights.getLanguages().containsAll(required), PublishRequirement.HIGHLIGHTS);
        checker.require(itinerary != null && !itinerary.steps().isEmpty()
                && itinerary.getLanguages().containsAll(required), PublishRequirement.ITINERARY);
    }

    /** Whether the meeting point is present and translated into every {@code required} language. */
    public boolean hasMeetingPointIn(Collection<Language> required) {
        return meetingPoint != null && meetingPoint.getLanguages().containsAll(required);
    }

    private static boolean hasAll(Localized field, Collection<Language> required) {
        return field != null && field.getLanguages().containsAll(required);
    }

    // ── Read accessors (package-private; the aggregate projects these into the read view) ────────────

    public Title title() {
        return title;
    }

    public ShortDescription shortDescription() {
        return shortDescription;
    }

    public LongDescription longDescription() {
        return longDescription;
    }

    public MeetingPoint meetingPoint() {
        return meetingPoint;
    }

    public Highlights highlights() {
        return highlights;
    }

    public Itinerary itinerary() {
        return itinerary;
    }

    /** The denormalized, stored set of languages the content is fully translated in (see {@link #contentLanguages}). */
    Set<Language> contentLanguages() {
        return contentLanguages;
    }

    /**
     * The languages this content is fully translated in: present in the (required) title <em>and</em> in every
     * other required field — the short and long descriptions, the highlights and the itinerary. A required field
     * that is absent or empty leaves no complete language, so the set collapses to empty (the content is complete
     * in a language only when all of it is). The meeting point is the one exception: it is optional, and restricts
     * the set only when present. Derived on demand, so it always reflects the current content.
     */
    public CompletedLanguages completedLanguages() {
        return new CompletedLanguages(computeLanguages());
    }

    /** Recompute the completed languages: title ∩ every required field; the meeting point restricts only when present. */
    private Set<Language> computeLanguages() {
        if (title == null) {
            return Set.of();
        }
        Set<Language> result = new HashSet<>(title.getLanguages());
        // Required fields — absent (null) or empty contributes no languages, collapsing the intersection.
        result.retainAll(shortDescription == null ? Set.of() : shortDescription.getLanguages());
        result.retainAll(longDescription == null ? Set.of() : longDescription.getLanguages());
        result.retainAll(highlights == null || highlights.items().isEmpty() ? Set.of() : highlights.getLanguages());
        result.retainAll(itinerary == null || itinerary.steps().isEmpty() ? Set.of() : itinerary.getLanguages());
        // Meeting point — optional: only restricts the set when it is present.
        if (meetingPoint != null) {
            result.retainAll(meetingPoint.getLanguages());
        }
        return result;
    }

    /** Return a copy with {@link #contentLanguages} recomputed from the current parts — call after any create/edit. */
    ExcursionContent withComputedLanguages() {
        return this.withContentLanguages(computeLanguages());
    }
}