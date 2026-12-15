package com.example.demo.review.internal.web.admin;

import com.example.demo.review.ReviewQueries;
import com.example.demo.review.ReviewedService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** One row of the admin ledger — {@code ReviewQueries.AdminReviewItem}, passed through 1:1. */
public record AdminReviewView(UUID id, String bookingReference, int legIndex, ReviewedService serviceKind,
        UUID serviceId, String excursionSlug, UUID ownerId, boolean adminSeeded, boolean submitted,
        Integer overallRating, Integer platformRating, String comment, String websiteComment,
        boolean consentToPublish, boolean showName, boolean adminPublished, String textModeration,
        String textLanguage, boolean publiclyVisible, Instant createdAt, Instant submittedAt,
        List<ReviewQueries.AdminReviewPoint> points) {

    static AdminReviewView from(ReviewQueries.AdminReviewItem item) {
        return new AdminReviewView(item.id(), item.bookingReference(), item.legIndex(), item.serviceKind(),
                item.serviceId(), item.excursionSlug(), item.ownerId(), item.adminSeeded(), item.submitted(),
                item.overallRating(), item.platformRating(), item.comment(), item.websiteComment(),
                item.consentToPublish(), item.showName(), item.adminPublished(), item.textModeration(),
                item.textLanguage(), item.publiclyVisible(), item.createdAt(), item.submittedAt(),
                item.points());
    }
}
