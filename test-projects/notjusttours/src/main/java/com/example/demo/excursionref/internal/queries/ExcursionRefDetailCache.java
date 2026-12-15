package com.example.demo.excursionref.internal.queries;

import com.example.demo.excursionref.BookingFieldView;
import com.example.demo.excursionref.CategoryView;
import com.example.demo.excursionref.InfoItemView;
import com.example.demo.excursionref.ReviewPointView;
import com.example.demo.excursionref.TagView;
import java.util.List;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

/**
 * The cache boundary for the excursionref read side. Each method caches the <strong>full ordered
 * {@code Detail} list</strong> for one aggregate type (one entry per cache); {@link ExcursionRefQueriesHandler}
 * derives every read — list, active-only, by-id, by-type, search — in memory from these lists. Reference data
 * is small and rarely written, so caching the whole list maximises hit rate and makes eviction a single
 * {@code clear()} per type (see {@link ExcursionRefCacheEvictionListener}).
 *
 * <p>A separate bean from the handler on purpose: the {@code @Cacheable} calls must cross a proxy boundary, and
 * the handler's own methods would bypass the cache aspect via self-invocation. Callers must treat the returned
 * lists as <strong>immutable</strong> (they are shared cache values).
 */
@Component
class ExcursionRefDetailCache {

    private final CategoryReadRepository categories;
    private final TagReadRepository tags;
    private final InfoItemReadRepository infoItems;
    private final ReviewPointReadRepository reviewPoints;
    private final BookingFieldReadRepository bookingFields;

    ExcursionRefDetailCache(CategoryReadRepository categories, TagReadRepository tags,
                            InfoItemReadRepository infoItems, ReviewPointReadRepository reviewPoints,
                            BookingFieldReadRepository bookingFields) {
        this.categories = categories;
        this.tags = tags;
        this.infoItems = infoItems;
        this.reviewPoints = reviewPoints;
        this.bookingFields = bookingFields;
    }

    @Cacheable(ExcursionRefCaches.CATEGORIES)
    List<CategoryView.Detail> categories() {
        return categories.findAllDetails();
    }

    @Cacheable(ExcursionRefCaches.TAGS)
    List<TagView.Detail> tags() {
        return tags.findAllDetails();
    }

    @Cacheable(ExcursionRefCaches.INFO_ITEMS)
    List<InfoItemView.Detail> infoItems() {
        return infoItems.findAllDetails();
    }

    @Cacheable(ExcursionRefCaches.REVIEW_POINTS)
    List<ReviewPointView.Detail> reviewPoints() {
        return reviewPoints.findAllDetails();
    }

    @Cacheable(ExcursionRefCaches.BOOKING_FIELDS)
    List<BookingFieldView.Detail> bookingFields() {
        return bookingFields.findAllDetails();
    }
}
