package com.example.demo.getyourguide.internal.infrastructure.persistence;

import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.usecases.RecordRemoteLinksUseCase.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.connection.RemoteConnectionState;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import static com.example.demo.getyourguide.internal.infrastructure.persistence.SavedReservationFlowTest.*;
import static org.assertj.core.api.Assertions.*;

class GygRemoteLinksFlowTest {
    SavedReservationFlowTest f;
    RecordRemoteLinksHandler handler;

    @BeforeAll static void database() {
        SavedReservationFlowTest.database();
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V27__gyg_admin_product_creation.sql")).execute(ds);
    }
    @AfterAll static void close() { SavedReservationFlowTest.close(); }
    @BeforeEach void setup() {
        new JdbcTemplate(ds).update("delete from gyg_admin_product_commands");
        new JdbcTemplate(ds).execute("truncate table gyg_domain_products cascade");
        f = new SavedReservationFlowTest(); f.setup();
        handler = new RecordRemoteLinksHandler(f.products, new JdbcProductCreationJournal(ds, f.manager), f.clock);
    }
    Command command(GygProduct p, String key, Long activity, long remoteOption) {
        return new Command(new AdminContext(p.snapshot().environment(), f.actor, Optional.of(key)), p.snapshot().id(), p.version(),
                Optional.ofNullable(activity), List.of(new OptionLinkInput(p.snapshot().options().getFirst().id(), remoteOption)));
    }
    GygProduct saved() { return f.products.findById(ENV, f.product.snapshot().id()).orElseThrow(); }
    GygProduct other(ChannelEnvironment environment) {
        return f.tx.execute(tx -> f.products.save(GygProduct.createDraft(UUID.randomUUID(), environment, ProductContent.empty(),
                List.of(new GygProduct.DraftOption(new ExcursionMapping(UUID.randomUUID(),
                        new DraftAttendance(DraftAttendance.Kind.MEETING_POINT, null, null)), null, null)), f.actor, NOW)));
    }
    FailureKind kind(Command c) { return handler.execute(c).fold(r -> null, Failure::kind); }

    @Test void persistsReferencesWithoutChangingRoutingConfigurationOrCapacity() {
        var before = f.product.snapshot();
        var result = handler.execute(command(f.product, "link", 1488125L, 2273444)).getSuccess().orElseThrow();
        assertThat(result.verification()).hasSize(2).allMatch(v -> !v.remotelyVerified());
        var after = saved().snapshot();
        assertThat(after.remoteActivity().activityId()).isEqualTo(1488125);
        assertThat(after.remoteActivity().linkedBy()).isEqualTo(f.actor);
        assertThat(after.options().getFirst().remoteOption().optionId()).isEqualTo(2273444);
        assertThat(after.options().getFirst().remoteOption().linkedAt()).isEqualTo(NOW);
        assertThat(after.state()).isEqualTo(before.state());
        for (int i = 0; i < before.options().size(); i++) {
            var a = after.options().get(i); var b = before.options().get(i);
            assertThat(a.supplierProductId()).isEqualTo(b.supplierProductId());
            assertThat(a.configuration()).isEqualTo(b.configuration());
            assertThat(a.configurationRevision()).isEqualTo(b.configurationRevision());
            assertThat(a.state()).isEqualTo(b.state());
            assertThat(a.remoteConnectionState()).isEqualTo(RemoteConnectionState.UNLINKED);
        }
        assertThat(f.products.findByRemoteOptionId(ENV, 2273444).orElseThrow().snapshot().id()).isEqualTo(before.id());
        assertThat(f.available(0, AM)).isEqualTo(10);
        f.hold(f.command(0, AM, "after-link", f.party(2, 0)));
        assertThat(f.available(0, AM)).isEqualTo(8);
    }

    @Test void replaysOriginalResponseAndRejectsChangedKeyOrStaleVersion() {
        var c = command(f.product, "retry", 100L, 200);
        var first = handler.execute(c).getSuccess().orElseThrow();
        assertThat(handler.execute(c).getSuccess()).contains(first);
        assertThat(saved().version()).isEqualTo(f.product.version() + 1);
        assertThat(kind(command(f.product, "retry", 100L, 201))).isEqualTo(FailureKind.IDEMPOTENCY_CONFLICT);
        assertThat(kind(command(f.product, "stale", 100L, 200))).isEqualTo(FailureKind.VERSION_CONFLICT);
        assertThat(handler.execute(command(saved(), "noop", 100L, 200)).getSuccess().orElseThrow().product().version())
                .isEqualTo(first.product().version());
    }

    @Test void rejectsDuplicatesAtomicallyAndAllowsSameIdsInDifferentEnvironments() {
        assertThat(handler.execute(command(f.product, "first", 100L, 200)).isSuccess()).isTrue();
        var second = other(ENV);
        assertThat(kind(command(second, "duplicate-option", 101L, 200))).isEqualTo(FailureKind.REFERENCE_MISMATCH);
        assertThat(kind(command(second, "duplicate-activity", 100L, 201))).isEqualTo(FailureKind.REFERENCE_MISMATCH);
        var unchanged = f.products.findById(ENV, second.snapshot().id()).orElseThrow();
        assertThat(unchanged.version()).isEqualTo(second.version());
        assertThat(unchanged.snapshot().remoteActivity()).isNull();
        assertThat(unchanged.snapshot().options().getFirst().remoteOption()).isNull();
        assertThat(handler.execute(command(other(ChannelEnvironment.PRODUCTION), "other-env", 100L, 200)).isSuccess()).isTrue();
    }

    @Test void concurrentOwnersCannotClaimTheSameOption() throws Exception {
        var second = other(ENV);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var gate = new CountDownLatch(1);
            var a = executor.submit(() -> { gate.await(); return handler.execute(command(f.product, "race-a", null, 200)); });
            var b = executor.submit(() -> { gate.await(); return handler.execute(command(second, "race-b", null, 200)); });
            gate.countDown();
            var results = List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS));
            assertThat(results.stream().filter(r -> r.isSuccess())).hasSize(1);
            assertThat(results.stream().filter(r -> r.isFailure()).findFirst().orElseThrow().fold(r -> null, Failure::kind))
                    .isEqualTo(FailureKind.REFERENCE_MISMATCH);
        }
    }

    @Test void rejectsInvalidAndForeignOptionsWithoutPartialActivityWrite() {
        assertThat(kind(command(f.product, "zero", 100L, 0))).isEqualTo(FailureKind.INVALID_INPUT);
        assertThat(kind(command(f.product, "negative", -1L, 200))).isEqualTo(FailureKind.INVALID_INPUT);
        var c = command(f.product, "foreign", 100L, 200);
        assertThat(kind(new Command(c.context(), c.productId(), c.expectedVersion(), c.remoteActivityId(),
                List.of(new OptionLinkInput(UUID.randomUUID(), 200))))).isEqualTo(FailureKind.NOT_FOUND);
        assertThat(saved().snapshot().remoteActivity()).isNull();
        assertThat(saved().version()).isEqualTo(f.product.version());
        assertThat(kind(new Command(c.context(), c.productId(), c.expectedVersion(), Optional.empty(), List.of(c.options().getFirst(), c.options().getFirst()))))
                .isEqualTo(FailureKind.INVALID_INPUT);
    }

    @Test void canRecordWhileEnabledButCannotRetargetOrModifyArchivedOptions() {
        f.product = f.tx.execute(tx -> {
            var p = saved(); p.enableOptionSales(f.options.getFirst().id(), f.actor, NOW); p.enableSales(f.actor, NOW);
            return f.products.save(p);
        });
        assertThat(handler.execute(command(f.product, "enabled", null, 200)).isSuccess()).isTrue();
        assertThat(saved().snapshot().state()).isEqualTo(ProductState.ENABLED);
        assertThat(kind(command(saved(), "retarget", null, 201))).isEqualTo(FailureKind.INVALID_STATE);
        f.tx.executeWithoutResult(tx -> { var p = saved(); p.archiveOption(f.options.get(1).id(), "Test", f.actor, NOW); f.products.save(p); });
        var c = command(saved(), "archived", 100L, 202);
        assertThat(kind(new Command(c.context(), c.productId(), c.expectedVersion(), c.remoteActivityId(),
                List.of(new OptionLinkInput(f.options.get(1).id(), 202))))).isEqualTo(FailureKind.INVALID_STATE);
        assertThat(saved().snapshot().remoteActivity()).isNull();
    }

    @Test void recordingDoesNotReactivateADeactivatedConnection() {
        f.product = f.tx.execute(tx -> {
            var p = saved(); var s = p.snapshot();
            var options = s.options().stream().map(o -> new GygOption.State(o.id(), o.supplierProductId(), o.title(), o.description(),
                    o.state(), o.configurationRevision(), o.mapping(), o.configuration(), o.remoteOption(), RemoteConnectionState.DEACTIVATED)).toList();
            return f.products.save(GygProduct.restore(new GygProduct.State(s.id(), s.environment(), s.content(), s.state(),
                    s.remoteActivity(), options, s.audit(), s.transitions()), p.version()));
        });
        assertThat(handler.execute(command(f.product, "deactivated", null, 200)).isSuccess()).isTrue();
        assertThat(saved().snapshot().options().getFirst().remoteConnectionState()).isEqualTo(RemoteConnectionState.DEACTIVATED);
    }
}
