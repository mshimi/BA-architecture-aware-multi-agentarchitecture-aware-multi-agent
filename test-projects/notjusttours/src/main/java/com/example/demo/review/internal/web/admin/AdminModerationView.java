package com.example.demo.review.internal.web.admin;

import com.example.demo.review.ReviewQueries;
import com.example.demo.review.ReviewedService;
import java.time.Instant;
import java.util.UUID;

/** One entry of the admin's moderation queue — the texts waiting for a verdict. */
public record AdminModerationView(UUID id, UUID ownerId, ReviewedService serviceKind, String comment,
        String websiteComment, Instant submittedAt) {

    static AdminModerationView from(ReviewQueries.ModerationItem item) {
        return new AdminModerationView(item.id(), item.ownerId(), item.serviceKind(), item.comment(),
                item.websiteComment(), item.submittedAt());
    }
}
