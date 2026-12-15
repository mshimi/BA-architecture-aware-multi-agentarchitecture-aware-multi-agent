package com.example.demo.catalog.internal.domain.excursion.publication;

/**
 * One item on an excursion's publication checklist — a single thing that must be in place before it may go live.
 * A {@link ReadinessReport} is a list of the requirements an excursion does <em>not</em> yet satisfy, so the
 * supplier / admin knows exactly what to fix.
 *
 * <p>Each value carries a stable {@link #code()} (for the API / i18n on the client), the {@link Section} of the
 * admin UI that fixes it (a deep-link hint, mirroring the tabs), and a default English {@link #message()}.
 */
public enum PublishRequirement {

    TITLE("title", Section.CONTENT, "A title is required"),
    SHORT_DESCRIPTION("short_description", Section.CONTENT, "A short description is required"),
    LONG_DESCRIPTION("long_description", Section.CONTENT, "A long description is required"),
    HIGHLIGHTS("highlights", Section.CONTENT, "At least one highlight is required"),
    ITINERARY("itinerary", Section.CONTENT, "At least one itinerary step is required"),
    MEETING_POINT("meeting_point", Section.CONTENT,
            "A meeting point is required when guests can book without transfer"),
    COVER_IMAGE("cover_image", Section.MEDIA, "A cover image is required"),
    GALLERY_IMAGES("gallery_images", Section.MEDIA,
            "At least " + PublishReadinessChecker.MIN_GALLERY_IMAGES + " gallery images are required"),
    CATEGORY("category", Section.CLASSIFICATION, "At least one category is required"),
    CANCELLATION_POLICY("cancellation_policy", Section.POLICIES, "A cancellation policy is required"),
    CHILDREN_POLICY("children_policy", Section.POLICIES, "A children policy is required when children are allowed"),
    TRANSFER_AREA("transfer_area", Section.TRANSFER,
            "At least one transfer area is required when transfer is offered"),
    // Commercial readiness: without both, a published excursion silently never gets a live storefront row —
    // it resolves to NoActivePrice forever and nobody is told. Checked application-side (the commercials live
    // in their own repositories), see CommercialPublicationValidator.
    ACTIVE_SCHEDULE("active_schedule", Section.COMMERCIALS, "At least one active schedule is required"),
    ACTIVE_PRICE_RULE("active_price_rule", Section.COMMERCIALS,
            "At least one active price rule matching the excursion's type is required");

    private final String code;
    private final Section section;
    private final String message;

    PublishRequirement(String code, Section section, String message) {
        this.code = code;
        this.section = section;
        this.message = message;
    }

    /** Stable machine code (snake_case) — the client keys off this for localization / deep-linking. */
    public String code() {
        return code;
    }

    /** The area of the admin UI that satisfies this requirement. */
    public Section section() {
        return section;
    }

    /** A default English description of what is missing. */
    public String message() {
        return message;
    }

    /** The part of the excursion (≈ the admin tab) a requirement belongs to. */
    public enum Section {
        CONTENT,
        MEDIA,
        CLASSIFICATION,
        POLICIES,
        TRANSFER,
        COMMERCIALS
    }
}
