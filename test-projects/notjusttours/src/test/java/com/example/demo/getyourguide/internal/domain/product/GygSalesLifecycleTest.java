package com.example.demo.getyourguide.internal.domain.product;

import com.example.demo.getyourguide.internal.domain.product.schedule.OptionSchedulePolicy.InheritSourceDepartures;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.language.Language;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

/** Local sales intent: transition table, edit policy per state, and the append-only history. */
class GygSalesLifecycleTest {
    static final UUID ACTOR = UUID.randomUUID();
    static final Instant NOW = Instant.parse("2026-09-14T10:00:00Z");
    static final Translated<String> EMPTY = new Translated<>(Map.of());
    static final Translated<String> TITLE = new Translated<>(Map.of(Language.ENGLISH, "Cairo"));

    @Test void optionsEnableWhileTheProductIsStillADraftAndTheProductNeedsOneEnabledOption() {
        var product = product();
        var option = product.snapshot().options().getFirst().id();
        assertThatThrownBy(() -> product.enableSales(ACTOR, NOW)).isInstanceOf(IllegalStateException.class).hasMessageContaining("at least one option");
        product.enableOptionSales(option, ACTOR, NOW);
        assertThat(product.snapshot().options().getFirst().state()).isEqualTo(OptionState.ENABLED);
        assertThat(product.snapshot().state()).isEqualTo(ProductState.DRAFT);
        assertThatThrownBy(() -> product.enableOptionSales(option, ACTOR, NOW)).isInstanceOf(IllegalStateException.class);
        product.enableSales(ACTOR, NOW.plusSeconds(1));
        assertThat(product.snapshot().state()).isEqualTo(ProductState.ENABLED);
        assertThatThrownBy(() -> product.enableSales(ACTOR, NOW)).isInstanceOf(IllegalStateException.class);
        assertThat(product.transitions()).extracting(SalesTransition::optionId, SalesTransition::operation)
                .containsExactly(tuple(option, SalesTransition.Operation.ENABLE), tuple(null, SalesTransition.Operation.ENABLE));
        assertThat(product.snapshot().audit().updatedAt()).isEqualTo(NOW.plusSeconds(1));
    }

    @Test void enabledFreezesEditsAndDisabledReopensThemWithAReason() {
        var product = product();
        var option = product.snapshot().options().getFirst().id();
        product.enableOptionSales(option, ACTOR, NOW);
        product.enableSales(ACTOR, NOW);
        assertThatThrownBy(() -> product.editContent(new ProductContent(TITLE, EMPTY, List.of()), ACTOR, NOW)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> product.editOptionWording(option, TITLE, EMPTY, ACTOR, NOW)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> product.configureOptionSchedule(option, new InheritSourceDepartures(), ACTOR, NOW)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> product.addDraftOption(meeting(), ACTOR, NOW)).isInstanceOf(IllegalStateException.class);
        for (var blank : Arrays.asList(null, "", "   "))
            assertThatThrownBy(() -> product.disableSales(blank, ACTOR, NOW)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> product.disableSales("x".repeat(501), ACTOR, NOW)).isInstanceOf(IllegalArgumentException.class);
        product.disableSales("  Season closed  ", ACTOR, NOW);
        assertThat(product.snapshot().state()).isEqualTo(ProductState.DISABLED);
        assertThat(product.transitions().getLast().reason()).isEqualTo("Season closed");
        assertThat(product.editContent(new ProductContent(TITLE, EMPTY, List.of()), ACTOR, NOW)).isTrue();
        product.addDraftOption(meeting(), ACTOR, NOW);
        // The option keeps its own intent: still enabled and therefore still frozen until it is disabled itself.
        assertThat(product.snapshot().options().getFirst().state()).isEqualTo(OptionState.ENABLED);
        assertThatThrownBy(() -> product.editOptionWording(option, TITLE, EMPTY, ACTOR, NOW)).isInstanceOf(IllegalStateException.class);
        product.disableOptionSales(option, "Price review", ACTOR, NOW);
        assertThat(product.editOptionWording(option, TITLE, EMPTY, ACTOR, NOW)).isTrue();
        assertThat(product.configureOptionSchedule(option, new InheritSourceDepartures(), ACTOR, NOW)).isTrue();
        assertThatThrownBy(() -> product.disableOptionSales(option, "again", ACTOR, NOW)).isInstanceOf(IllegalStateException.class);
        product.enableOptionSales(option, ACTOR, NOW);
        product.enableSales(ACTOR, NOW);
        assertThat(product.snapshot().state()).isEqualTo(ProductState.ENABLED);
    }

    @Test void draftsCanBeDisabledDirectlyAndArchivingIsTerminal() {
        var product = product();
        var option = product.snapshot().options().getFirst().id();
        product.disableOptionSales(option, "Not this season", ACTOR, NOW);
        assertThat(product.snapshot().options().getFirst().state()).isEqualTo(OptionState.DISABLED);
        product.disableSales("Not this season", ACTOR, NOW);
        assertThat(product.snapshot().state()).isEqualTo(ProductState.DISABLED);
        product.archiveOption(option, "Replaced", ACTOR, NOW);
        assertThat(product.snapshot().options().getFirst().state()).isEqualTo(OptionState.ARCHIVED);
        assertThatThrownBy(() -> product.enableOptionSales(option, ACTOR, NOW)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> product.disableOptionSales(option, "x", ACTOR, NOW)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> product.archiveOption(option, "x", ACTOR, NOW)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> product.enableSales(ACTOR, NOW)).isInstanceOf(IllegalStateException.class);
        product.archive("Listing retired", ACTOR, NOW);
        assertThat(product.snapshot().state()).isEqualTo(ProductState.ARCHIVED);
        var fresh = product.snapshot().options().get(1).id();
        assertThatThrownBy(() -> product.enableOptionSales(fresh, ACTOR, NOW)).isInstanceOf(IllegalStateException.class).hasMessageContaining("Archived");
        assertThatThrownBy(() -> product.disableSales("x", ACTOR, NOW)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> product.archive("x", ACTOR, NOW)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> product.editContent(new ProductContent(TITLE, EMPTY, List.of()), ACTOR, NOW)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> product.editOptionWording(fresh, TITLE, EMPTY, ACTOR, NOW)).isInstanceOf(IllegalStateException.class);
        assertThat(product.transitions()).hasSize(4);
    }

    @Test void historySurvivesSnapshotAndRestoreAndOlderSnapshotsCarryNone() {
        var product = product();
        var option = product.snapshot().options().getFirst().id();
        product.disableOptionSales(option, "Paused", ACTOR, NOW);
        var restored = GygProduct.restore(product.snapshot(), 3);
        assertThat(restored.transitions()).isEqualTo(product.transitions());
        assertThat(restored.snapshot()).isEqualTo(product.snapshot());
        var s = product.snapshot();
        var legacy = new GygProduct.State(s.id(), s.environment(), s.content(), s.state(), s.remoteActivity(), s.options(), s.audit(), null);
        assertThat(legacy.transitions()).isEmpty();
        assertThat(GygProduct.restore(legacy, 0).transitions()).isEmpty();
    }

    private static GygProduct product() {
        return GygProduct.createDraft(UUID.randomUUID(), ChannelEnvironment.SANDBOX, ProductContent.empty(), List.of(meeting(), meeting()), ACTOR, NOW);
    }
    private static GygProduct.DraftOption meeting() {
        return new GygProduct.DraftOption(new ExcursionMapping(UUID.randomUUID(), new DraftAttendance(DraftAttendance.Kind.MEETING_POINT, null, null)), EMPTY, EMPTY);
    }
}
