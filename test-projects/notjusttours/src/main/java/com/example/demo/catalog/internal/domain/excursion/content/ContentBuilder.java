package com.example.demo.catalog.internal.domain.excursion.content;

import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * Fluent builder for {@link ExcursionContent}: collect the per-language field texts, then {@link #build()} the
 * content. A convenience for assembling content up front (e.g. at excursion creation); it delegates to
 * {@link ExcursionContent#apply} so the title-seeds-the-block rule and the denormalized content languages are
 * applied exactly as for an ordinary edit. Ongoing edits go through {@code apply(current, ContentEdit)}.
 */
public class ContentBuilder {

    private Translated<String> title;
    private Translated<String> shortDescription;
    private Translated<String> longDescription;
    private Translated<String> meetingPointDescriptions;
    private String meetingPointAddress;
    private List<Translated<String>> highlights;
    private List<ItineraryStep.Texts> itinerary;

    /** Set the (required) per-language title — an English value is mandatory when {@link #build()} runs. */
    public ContentBuilder title(Translated<String> title) {
        this.title = title;
        return this;
    }

    public ContentBuilder shortDescription(Translated<String> shortDescription) {
        this.shortDescription = shortDescription;
        return this;
    }

    public ContentBuilder longDescription(Translated<String> longDescription) {
        this.longDescription = longDescription;
        return this;
    }

    /** Set the meeting point — per-language descriptions plus a language-neutral address. */
    public ContentBuilder meetingPoint(Translated<String> descriptions, String address) {
        this.meetingPointDescriptions = descriptions;
        this.meetingPointAddress = address;
        return this;
    }

    /** Set the highlights, ordered by list position. */
    public ContentBuilder highlights(List<Translated<String>> highlights) {
        this.highlights = highlights;
        return this;
    }

    /** Set the itinerary steps, ordered by list position. */
    public ContentBuilder itinerary(List<ItineraryStep.Texts> itinerary) {
        this.itinerary = itinerary;
        return this;
    }

    /** Assemble the {@link ExcursionContent} from the collected texts. */
    public ExcursionContent build() {
        return ExcursionContent.apply(null, new ContentEdit(
                title, shortDescription, longDescription,
                meetingPointDescriptions, meetingPointAddress, highlights, itinerary));
    }
}
