package com.example.demo.getyourguide.internal.domain.product;

import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.getyourguide.internal.domain.product.connection.*;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import java.time.Instant;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class GygDraftEditsTest {
    static final UUID ACTOR = UUID.randomUUID();
    static final Instant NOW = Instant.parse("2026-09-09T10:00:00Z");
    static final Translated<String> EMPTY = new Translated<>(Map.of());

    @Test void removalRejectsLinkedConfiguredAndNonDraftChildren() {
        var original = product(List.of(meeting()));
        var state = original.snapshot();
        var child = state.options().getFirst();
        var variants = List.of(
                new GygOption.State(child.id(), child.supplierProductId(), EMPTY, EMPTY, OptionState.ENABLED, 0, child.mapping(), null, null, RemoteConnectionState.UNLINKED),
                new GygOption.State(child.id(), child.supplierProductId(), EMPTY, EMPTY, OptionState.DRAFT, 1, child.mapping(), null, null, RemoteConnectionState.UNLINKED),
                new GygOption.State(child.id(), child.supplierProductId(), EMPTY, EMPTY, OptionState.DRAFT, 0, child.mapping(), null, new RemoteOptionLink(42, NOW, ACTOR), RemoteConnectionState.LINKED),
                new GygOption.State(child.id(), child.supplierProductId(), EMPTY, EMPTY, OptionState.DRAFT, 0, child.mapping(), new OptionConfiguration(null, null, null, null, null, null, null, null), null, RemoteConnectionState.UNLINKED));
        for (var variant : variants) {
            var product = GygProduct.restore(new GygProduct.State(state.id(), state.environment(), state.content(), state.state(), null, List.of(variant), state.audit(), List.of()), 0);
            assertThatThrownBy(() -> product.removeDraftOption(child.id(), ACTOR, NOW)).isInstanceOf(IllegalStateException.class);
            assertThat(product.snapshot().options()).containsExactly(variant);
        }
    }

    @Test void addingAndSplittingCannotExceedOneHundredOwnedOptions() {
        var areas = List.of(area(), area());
        var source = UUID.randomUUID();
        var grouped = new GygProduct.DraftOption(new ExcursionMapping(source,
                new DraftAttendance(DraftAttendance.Kind.PICKUP_GROUP, null, null, PickupGroup.from(PickupGroup.PricingPolicy.HIGHEST_PRICE, areas))), EMPTY, EMPTY);
        var selections = new ArrayList<GygProduct.DraftOption>();
        selections.add(grouped);
        for (int index = 1; index < 100; index++) selections.add(meeting());
        var product = product(selections);
        var before = product.snapshot();
        assertThatThrownBy(() -> product.addDraftOption(meeting(), ACTOR, NOW)).isInstanceOf(IllegalArgumentException.class);
        var split = areas.stream().map(area -> new GygProduct.DraftOption(new ExcursionMapping(source,
                new DraftAttendance(DraftAttendance.Kind.PICKUP, area.areaId(), area.transferRuleId())), EMPTY, EMPTY)).toList();
        assertThatThrownBy(() -> product.splitDraftOption(before.options().getFirst().id(), split, ACTOR, NOW)).isInstanceOf(IllegalArgumentException.class);
        assertThat(product.snapshot()).isEqualTo(before);
    }

    private static GygProduct product(List<GygProduct.DraftOption> options) {
        return GygProduct.createDraft(UUID.randomUUID(), ChannelEnvironment.SANDBOX, ProductContent.empty(), options, ACTOR, NOW);
    }
    private static GygProduct.DraftOption meeting() {
        return new GygProduct.DraftOption(new ExcursionMapping(UUID.randomUUID(), new DraftAttendance(DraftAttendance.Kind.MEETING_POINT, null, null)), EMPTY, EMPTY);
    }
    private static PickupGroup.Area area() {
        return new PickupGroup.Area(UUID.randomUUID(), UUID.randomUUID(), ACTOR, Currency.EUR, BigDecimal.TEN, 30, 60);
    }
}
