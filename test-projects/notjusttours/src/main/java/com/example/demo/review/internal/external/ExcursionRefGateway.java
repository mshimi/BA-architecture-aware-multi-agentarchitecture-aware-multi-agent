package com.example.demo.review.internal.external;

import com.example.demo.excursionref.ExcursionRefQueries;
import com.example.demo.excursionref.ReviewPointView;
import com.example.demo.review.internal.domain.ReviewPointSnapshot;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * ACL over the excursionref module's review-point master data: turns the assigned point ids into the frozen
 * {@link ReviewPointSnapshot}s a review stores. Only <strong>active</strong> points are frozen — a point
 * deactivated since it was assigned is silently skipped (it should no longer be asked). Order follows the
 * GIVEN list — catalog hands the ids in the excursion's effective display order (its own arrangement, else the
 * reference lists' global order), so the form asks in the order the detail page shows.
 */
@Component("reviewExcursionRefGateway")
public class ExcursionRefGateway {

    private final ExcursionRefQueries excursionRefs;

    ExcursionRefGateway(ExcursionRefQueries excursionRefs) {
        this.excursionRefs = excursionRefs;
    }

    public List<ReviewPointSnapshot> snapshots(List<UUID> pointIds) {
        if (pointIds == null || pointIds.isEmpty()) {
            return List.of();
        }
        Map<UUID, ReviewPointView.Summary> active = excursionRefs.activeReviewPoints().stream()
                .collect(Collectors.toMap(ReviewPointView.Summary::id, Function.identity(), (a, b) -> a));
        return pointIds.stream()
                .map(active::get)
                .filter(Objects::nonNull)
                .map(point -> new ReviewPointSnapshot(point.id(), point.slug(), point.label(), point.iconKey()))
                .toList();
    }
}