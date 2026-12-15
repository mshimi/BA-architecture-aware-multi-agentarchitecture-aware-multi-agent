package com.example.demo.review.internal.domain;

import com.example.demo.shared.domain.i18n.Translated;
import java.util.Objects;
import java.util.UUID;

/**
 * The frozen <strong>content</strong> of one review point as it was when the review was opened — not just
 * the id: the customer must see exactly what they were asked, even if the admin later renames or
 * repurposes the point in the reference catalog. Stored as JSON on the review row (a plain record — JSON
 * VOs must never be {@code @Embeddable}).
 */
public record ReviewPointSnapshot(UUID pointId, String slug, Translated<String> label, String iconKey) {

    public ReviewPointSnapshot {
        Objects.requireNonNull(pointId, "pointId");
        Objects.requireNonNull(label, "label");
    }
}