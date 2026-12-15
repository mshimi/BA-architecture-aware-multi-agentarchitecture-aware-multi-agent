package com.example.demo.review.internal.external;

import com.example.demo.geography.LocationType;
import com.example.demo.review.internal.domain.ReviewPointSnapshot;
import com.example.demo.transferref.TransferRefQueries;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * ACL over the transferref module's route-scoped review points: the frozen {@link ReviewPointSnapshot}s
 * for one journey leg running {@code start → target}. A {@code null} side (no place was frozen on the
 * leg) matches the general points only — transferref owns that rule.
 */
@Component("reviewTransferRefGateway")
public class TransferRefGateway {

    private final TransferRefQueries transferRefs;

    TransferRefGateway(TransferRefQueries transferRefs) {
        this.transferRefs = transferRefs;
    }

    public List<ReviewPointSnapshot> snapshotsForRoute(LocationType start, LocationType target) {
        return transferRefs.transferReviewPointsForRoute(start, target).stream()
                .map(point -> new ReviewPointSnapshot(point.id(), point.slug(), point.label(), point.iconKey()))
                .toList();
    }
}