package com.example.demo.excursionref.internal.queries;

/**
 * Cache names for the excursionref read side — one per aggregate type, each holding that type's full ordered
 * {@code Detail} list. Populated by {@link ExcursionRefDetailCache}, invalidated by
 * {@link ExcursionRefCacheEvictionListener}.
 */
final class ExcursionRefCaches {

    static final String CATEGORIES = "excursionref.categories";
    static final String TAGS = "excursionref.tags";
    static final String INFO_ITEMS = "excursionref.infoItems";
    static final String REVIEW_POINTS = "excursionref.reviewPoints";
    static final String BOOKING_FIELDS = "excursionref.bookingFields";

    private ExcursionRefCaches() {
    }
}
