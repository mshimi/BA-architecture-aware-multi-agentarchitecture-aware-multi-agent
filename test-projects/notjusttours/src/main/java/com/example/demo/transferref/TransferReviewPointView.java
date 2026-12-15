package com.example.demo.transferref;

import com.example.demo.geography.LocationType;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.UUID;

/**
 * Read model for the {@code TransferReviewPoint} aggregate, as a sealed interface over its two shapes: a
 * lightweight {@link Summary} (what the review module freezes per leg) and the full {@link Detail} (the admin
 * list / single fetch). Both carry the {@link RouteRule route rules}, so applicability can be answered without
 * a second read — resolve it with {@link #appliesTo(LocationType, LocationType)}, and the translated label
 * with {@link #label(Language)} (English fallback).
 */
public sealed interface TransferReviewPointView
        permits TransferReviewPointView.Summary, TransferReviewPointView.Detail {

    UUID id();

    String slug();

    String iconKey();

    Translated<String> label();

    /** The routes this point applies to. Empty ⇒ it applies nowhere (a parked point). */
    List<RouteRule> routes();

    default String label(Language language) {
        return label().get(language);
    }

    /**
     * Whether this point applies to a leg running {@code start → target} — the one matching implementation
     * lives in {@link RouteRule#matches(LocationType, LocationType)}.
     */
    default boolean appliesTo(LocationType start, LocationType target) {
        return routes().stream().anyMatch(rule -> rule.matches(start, target));
    }

    /** Lightweight projection for tables / pickers and for the review module's per-leg resolution. */
    record Summary(UUID id, String slug, String iconKey, Translated<String> label, List<RouteRule> routes)
            implements TransferReviewPointView {

        /**
         * Normalizes rather than validates: this constructor also runs inside Hibernate's dynamic
         * instantiation of the read projection, where a {@code null} JSON column must not blow up.
         */
        public Summary {
            routes = routes == null ? List.of() : List.copyOf(routes);
        }
    }

    /** Full projection for the admin list and detail view. */
    record Detail(UUID id, String slug, String iconKey, boolean active, int sortOrder, Translated<String> label,
            List<RouteRule> routes) implements TransferReviewPointView {

        /** Normalizes rather than validates — see {@link Summary}. */
        public Detail {
            routes = routes == null ? List.of() : List.copyOf(routes);
        }
    }
}
