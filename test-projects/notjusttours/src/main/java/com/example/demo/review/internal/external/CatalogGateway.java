package com.example.demo.review.internal.external;

import com.example.demo.catalog.ExcursionCardQueries;
import com.example.demo.catalog.ExcursionReviewFacts;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * ACL over the catalog module's read ports: {@link ExcursionReviewFacts} — what catalog knows about an
 * excursion at review-registration time (assigned review-point ids, the LIVE storefront row's id) — and
 * {@link ExcursionCardQueries} — whether the excursion is live <em>right now</em>, for a testimonial that
 * wants to name and link it.
 */
@Component("reviewCatalogGateway")
public class CatalogGateway {

    private final ExcursionReviewFacts facts;
    private final ExcursionCardQueries cards;

    CatalogGateway(ExcursionReviewFacts facts, ExcursionCardQueries cards) {
        this.facts = facts;
        this.cards = cards;
    }

    /** Empty when catalog does not know the excursion (deleted since the booking — register without facts). */
    public Optional<ExcursionFacts> forExcursion(UUID excursionId) {
        return facts.forExcursion(excursionId)
                .map(f -> new ExcursionFacts(f.reviewPointIds(), f.liveExcursionId(), f.slug(), f.supplierId()));
    }

    /**
     * The excursion's live storefront identity — its CURRENT slug and translated title — or empty when it
     * is not on sale right now. Asked at testimonial-snapshot rebuild, never per request: a quote about an
     * off-sale excursion keeps its text but loses its link, and the review's own frozen slug is deliberately
     * not trusted for this (it stops being current the moment catalog renames or delists).
     */
    public Optional<LiveExcursion> liveExcursion(UUID excursionId) {
        return cards.liveCard(excursionId)
                .map(card -> new LiveExcursion(card.slug(), card.title()));
    }

    /**
     * The review module's own copy of the facts — no catalog types leak past this gateway. {@code reviewPointIds}
     * arrive in the excursion's effective display order, which is the order the form asks them in.
     */
    public record ExcursionFacts(List<UUID> reviewPointIds, UUID liveExcursionId, String slug, UUID supplierId) {
    }

    /** A live excursion as a testimonial needs it: the link's slug and the display title. */
    public record LiveExcursion(String slug, Translated<String> title) {
    }
}
