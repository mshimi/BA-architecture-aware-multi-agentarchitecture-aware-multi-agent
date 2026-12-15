package com.example.demo.content.internal.queries;

import com.example.demo.content.internal.domain.faq.FaqCategory;
import java.util.List;

/**
 * The body of the storefront FAQ page: the matching {@code items} in display order, plus the {@code categories}
 * facet the page renders its filter chips from.
 *
 * <p><strong>The facet deliberately ignores the category filter.</strong> Counts are computed after the free-text
 * query but before categories are narrowed, so selecting "Booking" leaves every chip showing how many answers it
 * still holds — the visitor can see where else to look instead of being left with one chip reading its own count.
 * Categories with no matching FAQ are omitted entirely, so the page never renders a chip that leads nowhere.
 *
 * @param items      the FAQs matching every filter, in display order
 * @param categories one entry per category that still has at least one match, in {@link FaqCategory} order
 * @param total      how many {@code items} there are — the count the page shows next to the results
 */
public record FaqPageView(List<FaqView> items, List<CategoryCount> categories, int total) {

    /** One filter chip: a category and how many FAQs it holds under the current free-text query. */
    public record CategoryCount(FaqCategory category, int count) {
    }
}
