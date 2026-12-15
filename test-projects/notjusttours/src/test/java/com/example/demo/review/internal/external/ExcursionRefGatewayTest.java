package com.example.demo.review.internal.external;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.demo.excursionref.ExcursionRefQueries;
import com.example.demo.excursionref.ReviewPointView;
import com.example.demo.language.Language;
import com.example.demo.review.internal.domain.ReviewPointSnapshot;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The frozen points follow the order catalog hands over (the excursion's effective display order) — not the
 * reference data's — and a point that is no longer active is skipped, not frozen.
 */
class ExcursionRefGatewayTest {

    private static ReviewPointView.Summary point(UUID id, String slug, int sortOrder) {
        return new ReviewPointView.Summary(id, slug, null, new Translated<>(Map.of(Language.ENGLISH, slug)), sortOrder);
    }

    @Test
    void snapshotsKeepTheGivenOrderAndSkipInactivePoints() {
        UUID guide = UUID.randomUUID();
        UUID food = UUID.randomUUID();
        UUID retired = UUID.randomUUID();
        ExcursionRefQueries refs = mock(ExcursionRefQueries.class);
        // the reference data ranks guide (0) before food (1); the excursion arranged food first
        when(refs.activeReviewPoints()).thenReturn(List.of(point(guide, "guide", 0), point(food, "food", 1)));

        List<ReviewPointSnapshot> snapshots = new ExcursionRefGateway(refs).snapshots(List.of(food, retired, guide));

        assertThat(snapshots).extracting(ReviewPointSnapshot::pointId).containsExactly(food, guide);
        assertThat(snapshots.get(0).slug()).isEqualTo("food");
    }

    @Test
    void nothingAssignedFreezesNothing() {
        ExcursionRefQueries refs = mock(ExcursionRefQueries.class);
        assertThat(new ExcursionRefGateway(refs).snapshots(List.of())).isEmpty();
        assertThat(new ExcursionRefGateway(refs).snapshots(null)).isEmpty();
    }
}
