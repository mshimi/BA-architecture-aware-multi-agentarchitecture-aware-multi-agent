package com.example.demo.getyourguide.internal.infrastructure.persistence;

import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

/** The lifecycle history is an additive snapshot field: documents written before it still read, and it round-trips. */
class GygLifecycleSnapshotCompatibilityTest {
    @Test void snapshotsWithoutTransitionsReadBackWithAnEmptyHistoryAndHistoryRoundTrips() {
        var codec = new GygSnapshotCodec();
        var actor = UUID.randomUUID();
        var product = GygProduct.createDraft(UUID.randomUUID(), ChannelEnvironment.SANDBOX, ProductContent.empty(),
                List.of(new GygProduct.DraftOption(new ExcursionMapping(UUID.randomUUID(), new DraftAttendance(DraftAttendance.Kind.MEETING_POINT, null, null)), null, null)),
                actor, Instant.parse("2026-09-14T10:00:00Z"));
        product.disableOptionSales(product.snapshot().options().getFirst().id(), "Paused", actor, Instant.parse("2026-09-14T11:00:00Z"));
        var json = codec.write(product.snapshot());
        assertThat(json).contains("\"transitions\"");
        var legacy = json.replaceAll(",\"transitions\":\\[[^\\]]*\\]", "");
        assertThat(legacy).doesNotContain("transitions");
        var restored = codec.read(legacy, GygProduct.State.class);
        assertThat(restored.transitions()).isEmpty();
        assertThat(restored.options().getFirst().state()).isEqualTo(OptionState.DISABLED);
        var roundTrip = codec.read(json, GygProduct.State.class);
        assertThat(roundTrip).isEqualTo(product.snapshot());
        assertThat(roundTrip.transitions()).singleElement().satisfies(t -> {
            assertThat(t.operation()).isEqualTo(SalesTransition.Operation.DISABLE);
            assertThat(t.reason()).isEqualTo("Paused");
            assertThat(t.optionId()).isEqualTo(product.snapshot().options().getFirst().id());
        });
    }
}
