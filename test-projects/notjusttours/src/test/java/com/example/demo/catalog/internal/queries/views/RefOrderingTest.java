package com.example.demo.catalog.internal.queries.views;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The one ordering rule every read of an excursion's assigned refs shares — pure, so it is pinned here. */
class RefOrderingTest {

    /** A resolved ref as the mappers see it: id, slug (null when unresolved) and the reference's global rank. */
    private record Ref(UUID id, String slug, Integer rank) {
    }

    private final Ref zebra = new Ref(UUID.randomUUID(), "zebra", 0);
    private final Ref apple = new Ref(UUID.randomUUID(), "apple", 1);
    private final Ref mango = new Ref(UUID.randomUUID(), "mango", 2);
    private final Ref ghost = new Ref(UUID.randomUUID(), null, null); // no longer resolves

    private final Comparator<Ref> global = RefOrdering.globalOrder(Ref::id, Ref::rank, Ref::slug);

    @Test
    void withoutAnArrangementTheGlobalRankWinsAndUnresolvedComesLast() {
        List<Ref> arranged = RefOrdering.arrange(List.of(ghost, mango, apple, zebra), Ref::id, List.of(), global);
        assertThat(arranged).containsExactly(zebra, apple, mango, ghost);
    }

    @Test
    void tiesFallBackToSlugThenIdSoTwoReadsAgree() {
        Ref b = new Ref(UUID.randomUUID(), "b", 5);
        Ref a = new Ref(UUID.randomUUID(), "A", 5);
        Ref n1 = new Ref(UUID.fromString("00000000-0000-0000-0000-000000000001"), null, 5);
        Ref n2 = new Ref(UUID.fromString("00000000-0000-0000-0000-000000000002"), null, 5);
        assertThat(RefOrdering.arrange(List.of(n2, b, n1, a), Ref::id, null, global))
                .containsExactly(a, b, n1, n2);
    }

    @Test
    void anArrangementComesFirstInItsOrderAndTheRestFollowByGlobalOrder() {
        List<UUID> arrangement = List.of(mango.id(), zebra.id());
        List<Ref> arranged = RefOrdering.arrange(List.of(zebra, apple, mango, ghost), Ref::id, arrangement, global);
        assertThat(arranged).containsExactly(mango, zebra, apple, ghost);
    }

    @Test
    void anArrangementNamingSomethingNotAssignedIsHarmless() {
        List<UUID> stale = List.of(UUID.randomUUID(), apple.id(), UUID.randomUUID());
        assertThat(RefOrdering.arrange(List.of(zebra, apple, mango), Ref::id, stale, global))
                .containsExactly(apple, zebra, mango);
    }

    /** An info line as the mappers see it: kind rank (null = unresolved), custom flag, and rank / authoring index. */
    private record Line(UUID id, Integer kind, boolean custom, Integer rank) {
    }

    @Test
    void theInfoBlockGroupsByKindThenSharedBeforeCustomThenRank() {
        Line inclSharedLate = new Line(UUID.randomUUID(), 0, false, 7);
        Line inclSharedEarly = new Line(UUID.randomUUID(), 0, false, 2);
        Line inclCustom = new Line(UUID.randomUUID(), 0, true, 0);
        Line exclCustom = new Line(UUID.randomUUID(), 1, true, 0);
        Line exclShared = new Line(UUID.randomUUID(), 1, false, 9);
        Line unresolved = new Line(UUID.randomUUID(), null, false, null);
        Comparator<Line> info = RefOrdering.infoOrder(Line::id, Line::kind, Line::custom, Line::rank);

        List<Line> arranged = RefOrdering.arrange(
                List.of(unresolved, exclCustom, inclCustom, inclSharedLate, exclShared, inclSharedEarly),
                Line::id, List.of(), info);

        assertThat(arranged).containsExactly(inclSharedEarly, inclSharedLate, inclCustom, exclShared, exclCustom, unresolved);

        // and an arrangement may interleave kinds freely — the UI buckets by kind, so within a kind the order holds
        List<UUID> arrangement = List.of(inclCustom.id(), exclCustom.id(), inclSharedLate.id());
        assertThat(RefOrdering.arrange(arranged, Line::id, arrangement, info).stream().map(Line::id).toList())
                .startsWith(inclCustom.id(), exclCustom.id(), inclSharedLate.id());
    }

    @Test
    void arrangeNeverDependsOnTheInputIterationOrder() {
        Map<UUID, Ref> byId = Map.of(zebra.id(), zebra, apple.id(), apple, mango.id(), mango);
        List<Ref> one = RefOrdering.arrange(List.of(zebra, apple, mango), Ref::id, List.of(), global);
        List<Ref> two = RefOrdering.arrange(byId.values(), Ref::id, List.of(), global);
        assertThat(one).isEqualTo(two).containsExactly(zebra, apple, mango);
    }
}
