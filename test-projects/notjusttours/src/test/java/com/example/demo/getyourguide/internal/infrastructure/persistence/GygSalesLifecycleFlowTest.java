package com.example.demo.getyourguide.internal.infrastructure.persistence;

import com.example.demo.getyourguide.internal.application.ports.ProductSourceGateway;
import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.usecases.DisableOrArchiveSalesUseCase.Operation;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static com.example.demo.getyourguide.internal.infrastructure.persistence.SavedReservationFlowTest.*;

/** Enable, disable and archive against real repositories, the command journal, availability and reserve. */
class GygSalesLifecycleFlowTest {
    SavedReservationFlowTest f; SalesLifecycleHandler lifecycle; EditDraftProductHandler edits; DiscoverSavedSupplierProducts discovery; JdbcTemplate jdbc;
    @BeforeAll static void database() {
        SavedReservationFlowTest.database();
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V27__gyg_admin_product_creation.sql"),
                new ClassPathResource("db/migration/V33__gyg_product_state_check.sql")).execute(ds);
    }
    @AfterAll static void close() { SavedReservationFlowTest.close(); }
    @BeforeEach void setup() {
        f = new SavedReservationFlowTest(); f.setup(); jdbc = new JdbcTemplate(ds);
        jdbc.update("delete from gyg_admin_product_commands");
        f.tx.executeWithoutResult(s -> { var p = f.products.findById(ENV, f.product.snapshot().id()).orElseThrow();
            p.editContent(new ProductContent(new Translated<>(Map.of(Language.ENGLISH, "Saved Cairo")), null, List.of()), f.actor, NOW); f.product = f.products.save(p); });
        edits = new EditDraftProductHandler(f.products, mock(ProductSourceGateway.class), new JdbcProductCreationJournal(ds, f.manager), f.clock);
        lifecycle = new SalesLifecycleHandler(edits, f.journal, f.clock);
        discovery = new DiscoverSavedSupplierProducts(f.products, new JdbcSupplierOptionCandidates(ds));
    }
    UUID productId() { return f.product.snapshot().id(); }
    long version() { return f.products.findById(ENV, productId()).orElseThrow().version(); }
    ProductState productState() { return f.products.findById(ENV, productId()).orElseThrow().snapshot().state(); }
    OptionState optionState(int n) { return f.products.findById(ENV, productId()).orElseThrow().snapshot().options().get(n).state(); }
    AdminContext context(ChannelEnvironment env, String key) { return new AdminContext(env, f.actor, Optional.of(key)); }
    Result<EnableLocalSalesUseCase.Response, Failure> enable(SalesTarget target, String key) { return lifecycle.execute(new EnableLocalSalesUseCase.Command(context(ENV, key), target, version())); }
    Result<ProductView, Failure> change(SalesTarget target, Operation operation, String reason, String key) { return lifecycle.execute(new DisableOrArchiveSalesUseCase.Command(context(ENV, key), target, version(), operation, reason)); }
    SalesTarget option(int n) { return new OptionTarget(productId(), f.options.get(n).id()); }
    SalesTarget product() { return new ProductTarget(productId()); }
    long changes() { return jdbc.queryForObject("select count(*) from gyg_inventory_changes", Long.class); }
    static <T> FailureKind kind(Result<T, Failure> result) { return result.fold(x -> null, Failure::kind); }
    static <T> List<String> codes(Result<T, Failure> result) { return result.fold(x -> List.of(), failure -> failure.issues().stream().map(Issue::code).toList()); }

    @Test void optionsEnableFirstThenTheProductAndSellingContinues() {
        assertThat(codes(enable(product(), "p0"))).containsExactly("NO_ENABLED_READY_OPTION");
        assertThat(kind(enable(product(), "p0"))).isEqualTo(FailureKind.NOT_READY);
        long before = changes();
        var enabled = enable(option(0), "o1").getSuccess().orElseThrow();
        assertThat(enabled.product().options().getFirst().state()).isEqualTo(OptionState.ENABLED);
        assertThat(enabled.eligibility().eligible()).isTrue(); // a sandbox draft product still sells
        assertThat(changes()).isEqualTo(before + 1);
        var product = enable(product(), "p1").getSuccess().orElseThrow();
        assertThat(product.product().state()).isEqualTo(ProductState.ENABLED);
        assertThat(product.eligibility().eligible()).isTrue();
        assertThat(discovery.get(new DiscoverSupplierProductsUseCase.GetQuery(ENV, f.options.get(0).supplierProductId())).getSuccess()).isPresent();
        assertThat(f.available(0, AM)).isEqualTo(10);
        assertThat(f.hold(f.command(0, AM, "sale", f.party(2, 0))).state().name()).isEqualTo("HELD");
        assertThat(f.available(0, AM)).isEqualTo(8);
        assertThat(f.products.findById(ENV, productId()).orElseThrow().transitions()).hasSize(2);
    }

    @Test void productionAndUnconfiguredTargetsAreRefusedWithTheirIssues() {
        var production = f.tx.execute(s -> f.products.save(GygProduct.createDraft(UUID.randomUUID(), ChannelEnvironment.PRODUCTION, ProductContent.empty(),
                List.of(new GygProduct.DraftOption(new ExcursionMapping(UUID.randomUUID(), new DraftAttendance(DraftAttendance.Kind.MEETING_POINT, null, null)), null, null)), f.actor, NOW)));
        var refused = lifecycle.execute(new EnableLocalSalesUseCase.Command(context(ChannelEnvironment.PRODUCTION, "prod"),
                new OptionTarget(production.snapshot().id(), production.snapshot().options().getFirst().id()), production.version()));
        assertThat(kind(refused)).isEqualTo(FailureKind.NOT_READY);
        assertThat(codes(refused)).contains("ATTENDANCE_MISSING","INVENTORY_MISSING","TITLE_MISSING");
        f.tx.executeWithoutResult(s -> { var p = f.products.findById(ENV, productId()).orElseThrow();
            p.addDraftOption(new GygProduct.DraftOption(new ExcursionMapping(UUID.randomUUID(), new DraftAttendance(DraftAttendance.Kind.MEETING_POINT, null, null)), null, null), f.actor, NOW); f.products.save(p); });
        var bare = f.products.findById(ENV, productId()).orElseThrow().snapshot().options().get(2).id();
        var notReady = enable(new OptionTarget(productId(), bare), "bare");
        assertThat(kind(notReady)).isEqualTo(FailureKind.NOT_READY);
        assertThat(codes(notReady)).containsExactly("ATTENDANCE_MISSING", "SCHEDULE_MISSING", "PRICING_MISSING", "INVENTORY_MISSING", "TICKETING_MISSING");
        assertThat(kind(enable(new OptionTarget(productId(), UUID.randomUUID()), "missing"))).isEqualTo(FailureKind.NOT_FOUND);
    }

    @Test void disablingAnOptionStopsItsSalesOnlyAndReopensEditing() {
        enable(option(0), "o1"); enable(option(1), "o2"); enable(product(), "p1");
        assertThat(kind(edits.execute(new EditDraftOptionContentUseCase.Command(context(ENV, "w1"), productId(), f.options.get(0).id(), version(),
                new Translated<>(Map.of(Language.ENGLISH, "Renamed")), null)))).isEqualTo(FailureKind.INVALID_STATE);
        assertThat(kind(edits.execute(new EditProductContentUseCase.Command(context(ENV, "c1"), productId(), version(), ProductContent.empty())))).isEqualTo(FailureKind.INVALID_STATE);
        long before = changes();
        assertThat(kind(change(option(0), Operation.DISABLE, " ", "d0"))).isEqualTo(FailureKind.INVALID_INPUT);
        var disabled = change(option(0), Operation.DISABLE, "Price review", "d1").getSuccess().orElseThrow();
        assertThat(disabled.options().getFirst().state()).isEqualTo(OptionState.DISABLED);
        assertThat(disabled.state()).isEqualTo(ProductState.ENABLED);
        assertThat(changes()).isEqualTo(before + 1);
        assertThat(f.available(0, AM)).isZero();
        assertThat(f.failure(f.command(0, AM, "blocked", f.party(2, 0)))).isEqualTo(FailureKind.INSUFFICIENT_CAPACITY);
        assertThat(f.available(1, AM)).isEqualTo(10);
        assertThat(edits.execute(new EditDraftOptionContentUseCase.Command(context(ENV, "w2"), productId(), f.options.get(0).id(), version(),
                new Translated<>(Map.of(Language.ENGLISH, "Renamed")), null)).getSuccess()).isPresent();
        assertThat(f.products.findById(ENV, productId()).orElseThrow().transitions().getLast().reason()).isEqualTo("Price review");
    }

    @Test void archivingIsFinalAndRetriesReplayThroughTheJournal() {
        long sent = version();
        var retry = new EnableLocalSalesUseCase.Command(context(ENV, "o1"), option(0), sent);
        var first = lifecycle.execute(retry).getSuccess().orElseThrow();
        var replay = lifecycle.execute(retry).getSuccess().orElseThrow(); // identical retry: same answer, no second transition
        assertThat(replay.product().version()).isEqualTo(first.product().version()).isEqualTo(version());
        assertThat(replay.eligibility()).isEqualTo(first.eligibility());
        assertThat(f.products.findById(ENV, productId()).orElseThrow().transitions()).hasSize(1);
        // The same key with other input is a conflict; a fresh key with a stale version is a version conflict.
        assertThat(kind(lifecycle.execute(new EnableLocalSalesUseCase.Command(context(ENV, "o1"), option(0), version())))).isEqualTo(FailureKind.IDEMPOTENCY_CONFLICT);
        assertThat(kind(lifecycle.execute(new EnableLocalSalesUseCase.Command(context(ENV, "stale"), option(1), version() - 1)))).isEqualTo(FailureKind.VERSION_CONFLICT);
        long beforeArchive = version();
        lifecycle.execute(new DisableOrArchiveSalesUseCase.Command(context(ENV, "a1"), product(), beforeArchive, Operation.ARCHIVE, "Listing retired")).getSuccess().orElseThrow();
        assertThat(kind(lifecycle.execute(new DisableOrArchiveSalesUseCase.Command(context(ENV, "a1"), product(), beforeArchive, Operation.ARCHIVE, "Another reason")))).isEqualTo(FailureKind.IDEMPOTENCY_CONFLICT);
        assertThat(productState()).isEqualTo(ProductState.ARCHIVED);
        assertThat(optionState(0)).isEqualTo(OptionState.ENABLED);
        assertThat(kind(enable(product(), "p2"))).isEqualTo(FailureKind.INVALID_STATE);
        assertThat(kind(enable(option(1), "o2"))).isEqualTo(FailureKind.INVALID_STATE);
        assertThat(kind(change(option(0), Operation.DISABLE, "x", "d2"))).isEqualTo(FailureKind.INVALID_STATE);
        assertThat(kind(edits.execute(new EditProductContentUseCase.Command(context(ENV, "c2"), productId(), version(), ProductContent.empty())))).isEqualTo(FailureKind.INVALID_STATE);
        assertThat(discovery.get(new DiscoverSupplierProductsUseCase.GetQuery(ENV, f.options.get(0).supplierProductId())).fold(x -> null, Failure::kind)).isEqualTo(FailureKind.NOT_READY);
        assertThat(f.available(0, AM)).isZero();
    }
}
