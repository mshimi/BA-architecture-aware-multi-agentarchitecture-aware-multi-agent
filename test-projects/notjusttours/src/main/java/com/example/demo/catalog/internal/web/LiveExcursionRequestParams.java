package com.example.demo.catalog.internal.web;

import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.queries.inputs.LiveExcursionSearch;
import com.example.demo.catalog.internal.queries.inputs.LiveExcursionSort;
import com.example.demo.language.Language;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Maps the live-excursions listing query parameters into the read-side {@link LiveExcursionSearch} filter and
 * {@link LiveExcursionSort} ordering — shared by the admin and storefront controllers so the (identical) param
 * handling lives in one place. Every filter param is optional; an unset one leaves that criterion off.
 */
public final class LiveExcursionRequestParams {

    private LiveExcursionRequestParams() {
    }

    /** Build the filter from the (all optional) query params. */
    public static LiveExcursionSearch search(String title, Language titleLanguage, Set<Language> guideLanguages,
            Language contentLanguage, Set<UUID> categoryIds, Boolean offersTransfer, Set<UUID> transferAreaIds,
            UUID cityId, ExcursionType type, UUID supplierId, BigDecimal minPrice, BigDecimal maxPrice,
            Boolean hasOffer, Boolean childrenAllowed, String durationBucket, LocalDate availableOn) {
        LiveExcursionSearch.LiveExcursionSearchBuilder builder = LiveExcursionSearch.builder();
        if (title != null && !title.isBlank()) {
            if (titleLanguage != null) {
                builder.title(title, titleLanguage);
            } else {
                builder.title(title);
            }
        }
        if (guideLanguages != null && !guideLanguages.isEmpty()) {
            builder.guideLanguages(guideLanguages);
        }
        if (contentLanguage != null) {
            builder.contentLanguage(contentLanguage);
        }
        if (categoryIds != null && !categoryIds.isEmpty()) {
            builder.categoryIds(categoryIds);
        }
        if (offersTransfer != null) {
            builder.offersTransfer(offersTransfer);
        }
        if (transferAreaIds != null && !transferAreaIds.isEmpty()) {
            builder.transferAreaIds(transferAreaIds);
        }
        if (cityId != null) {
            builder.cityId(cityId);
        }
        if (type != null) {
            builder.type(type);
        }
        if (supplierId != null) {
            builder.supplierId(supplierId);
        }
        if (minPrice != null || maxPrice != null) {
            builder.priceRange(LiveExcursionSearch.PriceRange.of(minPrice, maxPrice));
        }
        if (hasOffer != null) {
            builder.hasOffer(hasOffer);
        }
        if (childrenAllowed != null) {
            builder.childrenAllowed(childrenAllowed);
        }
        LiveExcursionSearch.DurationRange durationRange = durationRange(durationBucket);
        if (durationRange != null) {
            builder.durationRange(durationRange);
        }
        if (availableOn != null) {
            builder.availableOn(availableOn);
        }
        return builder.build();
    }

    /** Map a UI "length" bucket to a minute range: {@code short} = under 3h, {@code half} = 3–6h, {@code full} = 6h+. */
    private static LiveExcursionSearch.DurationRange durationRange(String bucket) {
        if (bucket == null || bucket.isBlank()) {
            return null;
        }
        return switch (bucket.trim().toLowerCase()) {
            case "short" -> LiveExcursionSearch.DurationRange.atMost(179);
            case "half" -> LiveExcursionSearch.DurationRange.of(180, 359);
            case "full" -> LiveExcursionSearch.DurationRange.atLeast(360);
            default -> throw new IllegalArgumentException("Unknown duration bucket: " + bucket);
        };
    }

    /** Map the {@code sort} tokens (primary first) to a {@link LiveExcursionSort}; empty ⇒ the default order. */
    public static LiveExcursionSort sort(List<String> tokens) {
        if (tokens == null || tokens.isEmpty()) {
            return LiveExcursionSort.empty();
        }
        LiveExcursionSort.Builder builder = LiveExcursionSort.builder();
        for (String token : tokens) {
            switch (token.trim().toLowerCase()) {
                case "price_asc", "price_low_to_high" -> builder.priceLowToHigh();
                case "price_desc", "price_high_to_low" -> builder.priceHighToLow();
                case "booking_count" -> builder.bookingCount();
                case "review_count" -> builder.reviewCount();
                case "rating" -> builder.rating();
                case "duration" -> builder.durationShortToLong();
                default -> throw new IllegalArgumentException("Unknown sort key: " + token);
            }
        }
        return builder.build();
    }
}
