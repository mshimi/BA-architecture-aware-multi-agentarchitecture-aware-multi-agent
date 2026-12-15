package com.example.demo.catalog.internal.queries;

import com.example.demo.catalog.ExcursionReviewFacts;
import com.example.demo.catalog.internal.domain.live.State;
import com.example.demo.catalog.internal.external.ExcursionRefGateway;
import com.example.demo.catalog.internal.queries.views.RefOrdering;
import com.example.demo.shared.annotations.Queries;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Read-side handler implementing {@link ExcursionReviewFacts}: the assigned review-point ids off the
 * excursion's classification column, and the current LIVE row's id off the live projection.
 */
@Queries
class ExcursionReviewFactsHandler implements ExcursionReviewFacts {

    private final ExcursionReviewFactsRepository repository;
    private final ExcursionRefGateway refs;

    ExcursionReviewFactsHandler(ExcursionReviewFactsRepository repository, ExcursionRefGateway refs) {
        this.repository = repository;
        this.refs = refs;
    }

    @Override
    public Optional<Facts> forExcursion(UUID excursionId) {
        if (!repository.existsById(excursionId)) {
            return Optional.empty();
        }
        // One row whose value may be null (no points ever assigned) — both collapse to the empty set.
        Set<UUID> pointIds = repository.reviewPointIdsOf(excursionId).stream()
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(Set.of());
        List<UUID> arrangement = repository.reviewPointOrderOf(excursionId).stream()
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(List.of());
        UUID liveId = repository.liveExcursionIdOf(excursionId, State.LIVE).orElse(null);
        return Optional.of(new Facts(effectiveOrder(pointIds, arrangement), liveId,
                repository.slugOf(excursionId).orElse(null),
                repository.supplierIdOf(excursionId).orElse(null)));
    }

    /**
     * The same rule the storefront prints by (see {@link RefOrdering}): the excursion's own arrangement first,
     * everything else by the reference lists' global order — so the review form asks in the order the detail page
     * shows. The id set itself carries no order (a hash set), hence never iterated as such.
     */
    private List<UUID> effectiveOrder(Set<UUID> pointIds, List<UUID> arrangement) {
        if (pointIds.isEmpty()) {
            return List.of();
        }
        Map<UUID, ExcursionRefGateway.ReviewPointInfo> byId = refs.reviewPoints().stream()
                .collect(Collectors.toMap(ExcursionRefGateway.ReviewPointInfo::id, Function.identity()));
        return RefOrdering.arrange(pointIds, Function.identity(), arrangement,
                RefOrdering.globalOrder(Function.identity(),
                        id -> byId.containsKey(id) ? byId.get(id).sortOrder() : null,
                        id -> byId.containsKey(id) ? byId.get(id).slug() : null));
    }
}