package com.example.demo.getyourguide.internal.infrastructure.persistence;

import com.example.demo.getyourguide.internal.application.ports.ProductSourceGateway;
import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.usecases.ProductCreation.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.time.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import com.example.demo.shared.domain.money.Currency;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.SerializationFeature;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.testcontainers.containers.PostgreSQLContainer;
import static org.assertj.core.api.Assertions.*;

class GygProductCreationIntegrationTest {
    static final PostgreSQLContainer<?> DB = new PostgreSQLContainer<>("postgres:17-alpine");
    static DriverManagerDataSource dataSource;
    static final UUID SOURCE = UUID.randomUUID(), SECOND = UUID.randomUUID(), AREA = UUID.randomUUID(),
            RULE = UUID.randomUUID(), CITY = UUID.randomUUID(), NORTH = UUID.randomUUID(), MEDIA = UUID.randomUUID(), ACTOR = UUID.randomUUID();
    CreateProductHandler handler;
    EditDraftProductHandler editor;
    JdbcTemplate jdbc;
    GygProductRepository products;
    final Map<UUID, ProductSourceGateway.Source> sources = new HashMap<>();

    @BeforeAll static void database() {
        DB.start();
        dataSource = new DriverManagerDataSource(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword());
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V26__getyourguide_domain_repositories.sql")).execute(dataSource);
        var jdbc = new JdbcTemplate(dataSource);
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into gyg_domain_products(storage_key, environment, id, version, schema_version, state, snapshot)
                values ('legacy','SANDBOX',?,0,1,'DRAFT',
                '{"content":{"title":"Cairo","description":""},"options":[{"title":"Pickup","description":"Old"}]}'::jsonb)
                """, id);
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V27__gyg_admin_product_creation.sql")).execute(dataSource);
        assertThat(jdbc.queryForObject("select snapshot#>>'{content,title,ENGLISH}' from gyg_domain_products where storage_key='legacy'", String.class)).isEqualTo("Cairo");
        assertThat(jdbc.queryForObject("select snapshot#>>'{options,0,title,ENGLISH}' from gyg_domain_products where storage_key='legacy'", String.class)).isEqualTo("Pickup");
    }
    @AfterAll static void stop() { DB.stop(); }

    @BeforeEach void setup() {
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("truncate gyg_admin_product_commands, gyg_domain_option_keys, gyg_domain_products");
        products = new GygProductRepositoryAdapter(new JdbcAggregateStore(dataSource));
        sources.put(SOURCE, source(SOURCE));
        sources.put(SECOND, source(SECOND));
        handler = new CreateProductHandler(id -> Optional.ofNullable(sources.get(id)), products,
                new JdbcProductCreationJournal(dataSource, new DataSourceTransactionManager(dataSource)),
                Clock.fixed(Instant.parse("2026-09-08T12:00:00Z"), ZoneOffset.UTC));
        editor = new EditDraftProductHandler(products, id -> Optional.ofNullable(sources.get(id)),
                new JdbcProductCreationJournal(dataSource, new DataSourceTransactionManager(dataSource)),
                Clock.fixed(Instant.parse("2026-09-09T12:00:00Z"), ZoneOffset.UTC));
    }

    @Test void scheduleEditsRoundTripSeveralTimesPreserveSiblingsAndReplayAfterSourceLoss() {
        var created = handler.execute(new CreateProductFromExcursionUseCase.Command(context("schedule-create"),
                draft(null, null, List.of(option(SOURCE, AREA), option(SOURCE, null))))).getSuccess().orElseThrow();
        var id = created.options().getFirst().id();
        var available = new HashMap<UUID, com.example.demo.getyourguide.internal.application.ports.OptionScheduleSourceGateway.Source>();
        available.put(SOURCE, new com.example.demo.getyourguide.internal.application.ports.OptionScheduleSourceGateway.Source("Africa/Cairo", List.of(LocalTime.of(8,0), LocalTime.of(14,0))));
        var scheduler = new ConfigureOptionScheduleHandler(editor, sourceId -> Optional.ofNullable(available.get(sourceId)), Clock.fixed(Instant.parse("2026-09-10T00:00:00Z"), ZoneOffset.UTC));
        var input = new ConfigureOptionScheduleUseCase.Input(ConfigureOptionScheduleUseCase.Mode.RESTRICT_SOURCE,
                List.of(LocalTime.of(14,0), LocalTime.of(8,0)), List.of(new com.example.demo.getyourguide.internal.domain.shared.DateRange(LocalDate.of(2026,10,1), LocalDate.of(2026,10,31))));
        var command = new ConfigureOptionScheduleUseCase.Command(context("schedule-save"), created.id(), id, 0, input);
        var saved = scheduler.execute(command).getSuccess().orElseThrow();
        assertThat(saved.version()).isEqualTo(1);
        var state = products.findById(ChannelEnvironment.SANDBOX, created.id()).orElseThrow().snapshot();
        assertThat(state.options().getFirst().configurationRevision()).isEqualTo(1);
        assertThat(state.options().getFirst().supplierProductId()).isEqualTo(created.options().getFirst().supplierProductId());
        assertThat(state.options().getFirst().configuration().schedule()).isEqualTo(new com.example.demo.getyourguide.internal.domain.product.schedule.OptionSchedulePolicy.RestrictSourceDepartures(Set.of(LocalTime.of(8,0),LocalTime.of(14,0)),input.dateRanges()));
        assertThat(state.options().get(1).configuration()).isNull();
        assertThat(state.options().get(1).id()).isEqualTo(created.options().get(1).id());
        var noop = scheduler.execute(new ConfigureOptionScheduleUseCase.Command(context("schedule-noop"), created.id(), id, 1,
                new ConfigureOptionScheduleUseCase.Input(input.mode(),List.of(LocalTime.of(8,0),LocalTime.of(14,0)),input.dateRanges()))).getSuccess().orElseThrow();
        assertThat(noop.version()).isEqualTo(1);
        assertThat(products.findById(ChannelEnvironment.SANDBOX, created.id()).orElseThrow().snapshot().audit()).isEqualTo(state.audit());
        var inherit = scheduler.execute(new ConfigureOptionScheduleUseCase.Command(context("schedule-inherit"), created.id(), id, 1,
                new ConfigureOptionScheduleUseCase.Input(ConfigureOptionScheduleUseCase.Mode.INHERIT_SOURCE,List.of(),List.of()))).getSuccess().orElseThrow();
        assertThat(inherit.version()).isEqualTo(2);
        assertThat(products.findById(ChannelEnvironment.SANDBOX,created.id()).orElseThrow().snapshot().options().getFirst().configurationRevision()).isEqualTo(2);
        available.clear();
        assertThat(scheduler.execute(command).getSuccess().orElseThrow()).isEqualTo(saved);
        assertThat(products.findById(ChannelEnvironment.SANDBOX,created.id()).orElseThrow().version()).isEqualTo(2);
    }

    @Test void invalidSchedulesRollbackAndStaleOrConflictingKeysCannotOverwrite() {
        var created = handler.execute(new CreateProductFromExcursionUseCase.Command(context("schedule-validation-create"),
                draft(null,null,List.of(option(SOURCE,AREA))))).getSuccess().orElseThrow();
        var id = created.options().getFirst().id();
        var scheduler = new ConfigureOptionScheduleHandler(editor, sourceId -> Optional.of(new com.example.demo.getyourguide.internal.application.ports.OptionScheduleSourceGateway.Source("Africa/Cairo",List.of(LocalTime.of(8,0)))),Clock.systemUTC());
        var range = new com.example.demo.getyourguide.internal.domain.shared.DateRange(LocalDate.of(2026,10,2),LocalDate.of(2026,10,1));
        var invalids = List.of(
            new ConfigureOptionScheduleUseCase.Input(ConfigureOptionScheduleUseCase.Mode.RESTRICT_SOURCE,List.of(),List.of()),
            new ConfigureOptionScheduleUseCase.Input(ConfigureOptionScheduleUseCase.Mode.RESTRICT_SOURCE,List.of(LocalTime.NOON),List.of()),
            new ConfigureOptionScheduleUseCase.Input(ConfigureOptionScheduleUseCase.Mode.RESTRICT_SOURCE,Arrays.asList((LocalTime)null),List.of()),
            new ConfigureOptionScheduleUseCase.Input(ConfigureOptionScheduleUseCase.Mode.RESTRICT_SOURCE,List.of(LocalTime.of(8,0)),List.of(range)),
            new ConfigureOptionScheduleUseCase.Input(ConfigureOptionScheduleUseCase.Mode.INHERIT_SOURCE,List.of(LocalTime.of(8,0)),List.of()));
        for (var input: invalids) {
            var result=scheduler.execute(new ConfigureOptionScheduleUseCase.Command(context("schedule-invalid"),created.id(),id,0,input));
            assertThat(result.fold(value -> null,Failure::kind)).isEqualTo(FailureKind.INVALID_INPUT);
            assertThat(products.findById(ChannelEnvironment.SANDBOX,created.id()).orElseThrow().version()).isZero();
        }
        var valid = new ConfigureOptionScheduleUseCase.Input(ConfigureOptionScheduleUseCase.Mode.INHERIT_SOURCE,List.of(),List.of());
        assertThat(scheduler.execute(new ConfigureOptionScheduleUseCase.Command(context("schedule-invalid"),created.id(),id,0,valid)).isSuccess()).isTrue();
        assertThat(scheduler.execute(new ConfigureOptionScheduleUseCase.Command(context("schedule-stale"),created.id(),id,0,valid)).fold(value -> null,Failure::kind)).isEqualTo(FailureKind.VERSION_CONFLICT);
        assertThat(scheduler.execute(new ConfigureOptionScheduleUseCase.Command(context("schedule-invalid"),created.id(),id,1,valid)).fold(value -> null,Failure::kind)).isEqualTo(FailureKind.IDEMPOTENCY_CONFLICT);
        assertThat(scheduler.execute(new ConfigureOptionScheduleUseCase.Command(context("schedule-missing"),created.id(),UUID.randomUUID(),1,valid)).fold(value -> null,Failure::kind)).isEqualTo(FailureKind.NOT_FOUND);
        assertThat(editor.execute(new RemoveDraftOptionUseCase.Command(context("configured-remove"),created.id(),id,1)).fold(value -> null,Failure::kind)).isEqualTo(FailureKind.INVALID_STATE);
    }

    @Test void pricingRoundTripsManagedAndSourceModesWithoutOverwritingScheduleOrSiblings() {
        var created=handler.execute(new CreateProductFromExcursionUseCase.Command(context("price-create"),draft(null,null,List.of(option(SOURCE,AREA),option(SOURCE,null))))).getSuccess().orElseThrow();
        var id=created.options().getFirst().id();
        var schedule=new ConfigureOptionScheduleHandler(editor, sourceId->Optional.of(new com.example.demo.getyourguide.internal.application.ports.OptionScheduleSourceGateway.Source("Africa/Cairo",List.of(LocalTime.of(8,0)))),Clock.systemUTC());
        schedule.execute(new ConfigureOptionScheduleUseCase.Command(context("price-schedule"),created.id(),id,0,new ConfigureOptionScheduleUseCase.Input(ConfigureOptionScheduleUseCase.Mode.INHERIT_SOURCE,List.of(),List.of()))).getSuccess().orElseThrow();
        var available=new HashMap<UUID,com.example.demo.getyourguide.internal.application.ports.OptionPricingSourceGateway.Source>();
        available.put(SOURCE,new com.example.demo.getyourguide.internal.application.ports.OptionPricingSourceGateway.Source(Currency.EUR,false));
        var pricing=new ConfigureOptionPricingHandler(editor, sourceId->Optional.ofNullable(available.get(sourceId)),Clock.systemUTC(),testConfiguration());
        var input=new ConfigureOptionPricingUseCase.Input(ConfigureOptionPricingUseCase.Mode.MANAGED,Currency.EUR,List.of(
                new ConfigureOptionPricingUseCase.Price(com.example.demo.getyourguide.internal.domain.product.ticketing.TicketCategory.CHILD,BigDecimal.ZERO),
                new ConfigureOptionPricingUseCase.Price(com.example.demo.getyourguide.internal.domain.product.ticketing.TicketCategory.ADULT,new BigDecimal("100.00"))),null,null,null);
        var command=new ConfigureOptionPricingUseCase.Command(context("price-save"),created.id(),id,1,input);
        var saved=pricing.execute(command).getSuccess().orElseThrow();assertThat(saved.version()).isEqualTo(2);
        var detail=new JdbcGygProductQueries(dataSource).find(ChannelEnvironment.SANDBOX,created.id()).orElseThrow();
        assertThat(detail.options().getFirst().configuration().scheduleMode()).isEqualTo("INHERIT_SOURCE");
        assertThat(detail.options().getFirst().configuration().pricing().prices()).extracting(price->price.amount()).containsExactly("100.00","0.00");
        assertThat(detail.options().getFirst().configurationRevision()).isEqualTo(2);
        assertThat(pricing.execute(new ConfigureOptionPricingUseCase.Command(context("price-noop"),created.id(),id,2,input)).getSuccess().orElseThrow().version()).isEqualTo(2);
        var sourceInput=new ConfigureOptionPricingUseCase.Input(ConfigureOptionPricingUseCase.Mode.FROM_SOURCE,Currency.EUR,List.of(),new BigDecimal("20"),
                com.example.demo.getyourguide.internal.domain.product.pricing.RetailPricingPolicy.AdjustmentMethod.COVER_COMMISSION,RoundingMode.CEILING);
        var derived=pricing.execute(new ConfigureOptionPricingUseCase.Command(context("price-source"),created.id(),id,2,sourceInput)).getSuccess().orElseThrow();
        assertThat(derived.version()).isEqualTo(3);
        var state=products.findById(ChannelEnvironment.SANDBOX,created.id()).orElseThrow().snapshot();
        var policy=(com.example.demo.getyourguide.internal.domain.product.pricing.RetailPricingPolicy.FromSource)state.options().getFirst().configuration().pricing();
        assertThat(policy.applyTo(new com.example.demo.shared.domain.money.Money(new BigDecimal("100"),Currency.EUR)).amount()).isEqualByComparingTo("125");
        assertThat(state.options().getFirst().supplierProductId()).isEqualTo(created.options().getFirst().supplierProductId());
        assertThat(state.options().get(1).configuration()).isNull();assertThat(state.options().get(1).id()).isEqualTo(created.options().get(1).id());
        available.clear();assertThat(pricing.execute(command).getSuccess()).contains(saved);
        assertThat(products.findById(ChannelEnvironment.SANDBOX,created.id()).orElseThrow().version()).isEqualTo(3);
    }

    @Test void pricingRejectsPrecisionCurrencyMixedPayloadsAndConflictsWithRollback() {
        var created=handler.execute(new CreateProductFromExcursionUseCase.Command(context("price-invalid-create"),draft(null,null,List.of(option(SOURCE,AREA))))).getSuccess().orElseThrow();var id=created.options().getFirst().id();
        var pricing=new ConfigureOptionPricingHandler(editor, sourceId->Optional.of(new com.example.demo.getyourguide.internal.application.ports.OptionPricingSourceGateway.Source(Currency.EUR,false)),Clock.systemUTC(),testConfiguration());
        var mode=ConfigureOptionPricingUseCase.Mode.MANAGED;var adult=com.example.demo.getyourguide.internal.domain.product.ticketing.TicketCategory.ADULT;
        var valid=new ConfigureOptionPricingUseCase.Input(mode,Currency.EUR,List.of(new ConfigureOptionPricingUseCase.Price(adult,new BigDecimal("50.00"))),null,null,null);
        var invalids=List.of(new ConfigureOptionPricingUseCase.Input(mode,Currency.EUR,List.of(new ConfigureOptionPricingUseCase.Price(adult,new BigDecimal("1.001"))),null,null,null),
                new ConfigureOptionPricingUseCase.Input(mode,Currency.EUR,valid.prices(),BigDecimal.TEN,null,null),
                new ConfigureOptionPricingUseCase.Input(ConfigureOptionPricingUseCase.Mode.FROM_SOURCE,Currency.USD,List.of(),BigDecimal.TEN,com.example.demo.getyourguide.internal.domain.product.pricing.RetailPricingPolicy.AdjustmentMethod.ADD_MARKUP,RoundingMode.HALF_UP),
                new ConfigureOptionPricingUseCase.Input(ConfigureOptionPricingUseCase.Mode.FROM_SOURCE,Currency.EUR,List.of(),BigDecimal.TEN,null,RoundingMode.HALF_UP));
        for(var input:invalids) {
            assertThat(pricing.execute(new ConfigureOptionPricingUseCase.Command(context("price-invalid"),created.id(),id,0,input)).fold(value->null,Failure::kind)).isEqualTo(FailureKind.INVALID_INPUT);
            assertThat(products.findById(ChannelEnvironment.SANDBOX,created.id()).orElseThrow().version()).isZero();
        }
        assertThat(pricing.execute(new ConfigureOptionPricingUseCase.Command(context("price-invalid"),created.id(),id,0,valid)).isSuccess()).isTrue();
        assertThat(pricing.execute(new ConfigureOptionPricingUseCase.Command(context("price-stale"),created.id(),id,0,valid)).fold(value->null,Failure::kind)).isEqualTo(FailureKind.VERSION_CONFLICT);
        assertThat(pricing.execute(new ConfigureOptionPricingUseCase.Command(context("price-invalid"),created.id(),id,1,valid)).fold(value->null,Failure::kind)).isEqualTo(FailureKind.IDEMPOTENCY_CONFLICT);
    }

    @Test void emptyDraftAllowsMissingTranslationsAndHasNoOptions() {
        var result = handler.execute(new CreateDraftProductUseCase.Command(context("empty"), Optional.empty())).getSuccess().orElseThrow();
        assertThat(result.content().title().raw()).isEmpty();
        assertThat(result.options()).isEmpty();
        assertThat(result.state()).isEqualTo(ProductState.DRAFT);
        assertThat(products.findById(ChannelEnvironment.SANDBOX, result.id()).orElseThrow().snapshot().audit().createdBy()).isEqualTo(ACTOR);
    }

    @Test void copiesOnlySelectedFieldsAndKeepsAllTranslationsAndAttendance() {
        var input = draft(new CopySelection(true, false, List.of(MEDIA)), null, List.of(option(SOURCE, AREA), option(SOURCE, null)));
        var created = handler.execute(new CreateProductFromExcursionUseCase.Command(context("single"), input)).getSuccess().orElseThrow();
        assertThat(created.content().title()).isEqualTo(text("Cairo", "Kairo"));
        assertThat(created.content().description().raw()).isEmpty();
        assertThat(created.content().mediaIds()).containsExactly(MEDIA);
        assertThat(created.options()).hasSize(2).allSatisfy(option -> {
            assertThat(option.state()).isEqualTo(OptionState.DRAFT);
            assertThat(option.configuration()).isEmpty();
            assertThat(option.remoteOption()).isEmpty();
        });
        assertThat(created.options().getFirst().mapping().attendance().transferRuleId()).isEqualTo(RULE);
        assertThat(products.findById(ChannelEnvironment.SANDBOX, created.id()).orElseThrow().snapshot().content()).isEqualTo(created.content());
    }

    @Test void explicitEmptyOverrideDoesNotFallBackToCopiedSource() {
        var input = draft(new CopySelection(true, true, List.of()), new ContentOverrides(new Translated<>(Map.of()), text("Custom", "Eigene")), List.of(option(SOURCE, AREA)));
        var created = handler.execute(new CreateProductFromExcursionUseCase.Command(context("override"), input)).getSuccess().orElseThrow();
        assertThat(created.content().title().raw()).isEmpty();
        assertThat(created.content().description()).isEqualTo(text("Custom", "Eigene"));
    }

    @Test void multipleExcursionsShareOnlyAuthoredProductContent() {
        var input = new Draft(Mode.FROM_EXCURSIONS, null, null, new ContentOverrides(text("Museums", "Museen"), null),
                List.of(option(SOURCE, AREA), option(SECOND, AREA)));
        var created = handler.execute(new CreateProductFromExcursionsUseCase.Command(context("multi"), input)).getSuccess().orElseThrow();
        assertThat(created.options()).extracting(o -> o.mapping().excursionId()).containsExactly(SOURCE, SECOND);
        assertThat(created.content().title()).isEqualTo(text("Museums", "Museen"));
    }

    @Test void invalidSourceMediaAndPickupRollBackTheCommandAndAllOptions() {
        var invalids = List.of(
                draft(new CopySelection(false, false, List.of(UUID.randomUUID())), null, List.of(option(SOURCE, AREA))),
                draft(null, null, List.of(option(SOURCE, AREA), option(SOURCE, UUID.randomUUID()))),
                draft(null, null, List.of(option(SOURCE, AREA), option(SOURCE, AREA))),
                draft(null, null, List.of(option(SOURCE, AREA), option(UUID.randomUUID(), AREA))));
        for (var input : invalids) {
            assertThat(handler.execute(new CreateProductFromExcursionUseCase.Command(context("invalid"), input)).isFailure()).isTrue();
            assertThat(jdbc.queryForObject("select count(*) from gyg_domain_products", Integer.class)).isZero();
            assertThat(jdbc.queryForObject("select count(*) from gyg_admin_product_commands", Integer.class)).isZero();
        }
        assertThat(handler.execute(new CreateProductFromExcursionUseCase.Command(context("invalid"),
                draft(null, null, List.of(option(SOURCE, AREA))))).isSuccess()).isTrue();
    }

    @Test void identicalRetryReturnsOriginalEvenAfterSourceDisappearsAndConflictingReuseFails() {
        var input = draft(new CopySelection(true, true, List.of()), null, List.of(option(SOURCE, AREA)));
        var command = new CreateProductFromExcursionUseCase.Command(context("retry"), input);
        var first = handler.execute(command).getSuccess().orElseThrow();
        sources.clear();
        assertThat(handler.execute(command).getSuccess().orElseThrow()).isEqualTo(first);
        var conflict = handler.execute(new CreateDraftProductUseCase.Command(context("retry"), Optional.empty()));
        assertThat(conflict.fold(value -> null, Failure::kind)).isEqualTo(FailureKind.IDEMPOTENCY_CONFLICT);
        assertThat(jdbc.queryForObject("select count(*) from gyg_domain_products", Integer.class)).isEqualTo(1);
    }

    @Test void concurrentIdenticalRequestsCreateOneProduct() throws Exception {
        var command = new CreateDraftProductUseCase.Command(context("race"), Optional.empty());
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var start = new CountDownLatch(1);
            var tasks = new ArrayList<Future<UUID>>();
            for (int i = 0; i < 4; i++) tasks.add(executor.submit(() -> {
                start.await();
                return handler.execute(command).getSuccess().orElseThrow().id();
            }));
            start.countDown();
            var ids = new HashSet<UUID>();
            for (var task : tasks) ids.add(task.get(15, TimeUnit.SECONDS));
            assertThat(ids).hasSize(1);
            assertThat(jdbc.queryForObject("select count(*) from gyg_domain_products", Integer.class)).isEqualTo(1);
        }
    }

    @Test void commandIdentityIsIsolatedByEnvironmentAndActor() {
        var first = handler.execute(new CreateDraftProductUseCase.Command(context("same"), Optional.empty())).getSuccess().orElseThrow();
        var otherActor = new AdminContext(ChannelEnvironment.SANDBOX, UUID.randomUUID(), Optional.of("same"));
        var otherEnv = new AdminContext(ChannelEnvironment.PRODUCTION, ACTOR, Optional.of("same"));
        assertThat(handler.execute(new CreateDraftProductUseCase.Command(otherActor, Optional.empty())).getSuccess().orElseThrow().id()).isNotEqualTo(first.id());
        assertThat(handler.execute(new CreateDraftProductUseCase.Command(otherEnv, Optional.empty())).getSuccess().orElseThrow().id()).isNotEqualTo(first.id());
        assertThat(jdbc.queryForObject("select count(*) from gyg_domain_products", Integer.class)).isEqualTo(3);
    }

    @Test void highestPriceGroupPersistsAllRulesAndReplaysItsOriginalPrice() {
        var input = grouped(PickupGroup.PricingPolicy.HIGHEST_PRICE, List.of(AREA, NORTH));
        var command = new CreateProductFromExcursionUseCase.Command(context("group"), input);
        var created = handler.execute(command).getSuccess().orElseThrow();
        assertThat(created.options()).hasSize(1);
        var group = created.options().getFirst().mapping().attendance().pickupGroup();
        assertThat(group.transferAmount()).isEqualByComparingTo("70");
        assertThat(group.currency()).isEqualTo(Currency.EUR);
        var north = group.areas().stream().filter(area -> area.areaId().equals(NORTH)).findFirst().orElseThrow();
        assertThat(north.earliestMinutes()).isEqualTo(60);
        assertThat(north.latestMinutes()).isEqualTo(90);
        var south = group.areas().stream().filter(area -> area.areaId().equals(AREA)).findFirst().orElseThrow();
        assertThat(south.earliestMinutes()).isEqualTo(30);
        assertThat(south.latestMinutes()).isEqualTo(45);
        assertThat(group.areas()).extracting(PickupGroup.Area::areaId).containsExactlyInAnyOrder(AREA, NORTH);
        assertThat(group.areas()).extracting(PickupGroup.Area::transferAmount)
                .containsExactlyInAnyOrder(new BigDecimal("50"), new BigDecimal("70"));
        assertThat(products.findById(ChannelEnvironment.SANDBOX, created.id()).orElseThrow()
                .snapshot().options().getFirst().mapping().attendance().pickupGroup()).isEqualTo(group);
        sources.clear();
        assertThat(handler.execute(command).getSuccess().orElseThrow()).isEqualTo(created);
    }

    @Test void invalidGroupsRollBackAndCannotOverlapSingleAreaOptions() {
        var overlap = new ArrayList<>(grouped(PickupGroup.PricingPolicy.HIGHEST_PRICE, List.of(AREA, NORTH)).options());
        overlap.add(option(SOURCE, AREA));
        var invalids = List.of(
                grouped(PickupGroup.PricingPolicy.MATCHING_PRICE, List.of(AREA, NORTH)),
                grouped(PickupGroup.PricingPolicy.HIGHEST_PRICE, List.of(AREA, AREA)),
                grouped(PickupGroup.PricingPolicy.HIGHEST_PRICE, List.of(AREA, UUID.randomUUID())),
                grouped(null, List.of(AREA, NORTH)),
                draft(null, null, overlap));
        for (var input : invalids) {
            assertThat(handler.execute(new CreateProductFromExcursionUseCase.Command(context("bad-group"), input)).isFailure()).isTrue();
            assertThat(jdbc.queryForObject("select count(*) from gyg_domain_products", Integer.class)).isZero();
            assertThat(jdbc.queryForObject("select count(*) from gyg_admin_product_commands", Integer.class)).isZero();
        }
    }

    @Test void preGroupingRetryFingerprintsAndSnapshotsRemainCompatible() throws Exception {
        var input = draft(null, null, List.of(option(SOURCE, AREA)));
        var command = new CreateProductFromExcursionUseCase.Command(context("legacy-retry"), input);
        var created = handler.execute(command).getSuccess().orElseThrow();
        var mapper = JsonMapper.builder().enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS).build();
        String oldJson = mapper.writeValueAsString(input).replace(",\"pickupGroup\":null", "");
        String oldFingerprint = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(oldJson.getBytes(StandardCharsets.UTF_8)));
        jdbc.update("update gyg_admin_product_commands set fingerprint=?, result_state=result_state #- '{options,0,mapping,attendance,pickupGroup}'", oldFingerprint);
        sources.clear();
        assertThat(handler.execute(command).getSuccess().orElseThrow()).isEqualTo(created);
    }

    @Test void productListReadsSavedProductsAcrossEnvironmentsWithStablePagination() {
        var first = handler.execute(new CreateProductFromExcursionUseCase.Command(context("list-source"),
                draft(new CopySelection(true, false, List.of()), null, List.of(option(SOURCE, AREA)))))
                .getSuccess().orElseThrow();
        var newest = handler.execute(new CreateDraftProductUseCase.Command(context("list-empty"), Optional.empty()))
                .getSuccess().orElseThrow();
        var production = new AdminContext(ChannelEnvironment.PRODUCTION, ACTOR, Optional.of("list-prod"));
        handler.execute(new CreateDraftProductUseCase.Command(production, Optional.empty())).getSuccess().orElseThrow();
        jdbc.update("""
                update gyg_domain_products set snapshot=jsonb_set(snapshot, '{audit,createdAt}',
                '"2026-09-09T12:00:00Z"'::jsonb) where id=?
                """, newest.id());
        var queries = new JdbcGygProductQueries(dataSource);
        var all = queries.list(new com.example.demo.getyourguide.internal.queries.GygProductQueries.Query(null, 0, 20));
        assertThat(all.total()).isEqualTo(3);
        assertThat(all.items().getFirst().id()).isEqualTo(newest.id());
        var sourceRow = all.items().stream().filter(row -> row.id().equals(first.id())).findFirst().orElseThrow();
        assertThat(sourceRow.title()).isEqualTo(text("Cairo", "Kairo"));
        assertThat(sourceRow.optionCount()).isEqualTo(1);
        assertThat(all.items().getFirst().title().raw()).isEmpty();
        assertThat(all.items().getFirst().optionCount()).isZero();

        var firstPage = queries.list(new com.example.demo.getyourguide.internal.queries.GygProductQueries.Query(ChannelEnvironment.SANDBOX, 0, 1));
        var nextPage = queries.list(new com.example.demo.getyourguide.internal.queries.GygProductQueries.Query(ChannelEnvironment.SANDBOX, 1, 1));
        assertThat(firstPage.total()).isEqualTo(2);
        assertThat(firstPage.items()).extracting(row -> row.id()).containsExactly(newest.id());
        assertThat(nextPage.items()).extracting(row -> row.id()).containsExactly(first.id());
        assertThat(queries.list(new com.example.demo.getyourguide.internal.queries.GygProductQueries.Query(ChannelEnvironment.CERTIFICATION, 0, 20)).items()).isEmpty();
        var pastEnd = queries.list(new com.example.demo.getyourguide.internal.queries.GygProductQueries.Query(ChannelEnvironment.SANDBOX, 99, 20));
        assertThat(pastEnd.items()).isEmpty();
        assertThat(pastEnd.total()).isEqualTo(2);
    }

    @Test void productDetailsReadSavedChildrenWithoutRequiringCurrentSources() {
        var created = handler.execute(new CreateProductFromExcursionUseCase.Command(context("detail-group"),
                grouped(PickupGroup.PricingPolicy.HIGHEST_PRICE, List.of(AREA, NORTH)))).getSuccess().orElseThrow();
        sources.clear();
        var queries = new JdbcGygProductQueries(dataSource);
        var detail = queries.find(ChannelEnvironment.SANDBOX, created.id()).orElseThrow();
        assertThat(detail.version()).isEqualTo(created.version());
        assertThat(detail.content()).isEqualTo(created.content());
        assertThat(detail.audit().createdBy()).isEqualTo(ACTOR);
        assertThat(detail.options()).hasSize(1);
        var option = detail.options().getFirst();
        assertThat(option.mapping()).isEqualTo(created.options().getFirst().mapping());
        assertThat(option.mapping().attendance().pickupGroup().transferAmount()).isEqualByComparingTo("70");
        assertThat(option.supplierProductId()).isEqualTo(created.options().getFirst().supplierProductId().value());
        assertThat(option.configuration()).isNull();
        assertThat(option.remoteOptionId()).isNull();
        assertThat(queries.find(ChannelEnvironment.PRODUCTION, created.id())).isEmpty();
        assertThat(queries.find(ChannelEnvironment.SANDBOX, UUID.randomUUID())).isEmpty();
    }

    @Test void productDetailsReadEmptyContentAndMultipleDailyStartsFromStoredConfiguration() {
        var empty = handler.execute(new CreateDraftProductUseCase.Command(context("detail-empty"), Optional.empty())).getSuccess().orElseThrow();
        var queries = new JdbcGygProductQueries(dataSource);
        assertThat(queries.find(ChannelEnvironment.SANDBOX, empty.id()).orElseThrow().options()).isEmpty();
        var created = handler.execute(new CreateProductFromExcursionUseCase.Command(context("detail-times"),
                draft(new CopySelection(true, false, List.of(MEDIA)), null, List.of(option(SOURCE, AREA))))).getSuccess().orElseThrow();
        var saved = products.findById(ChannelEnvironment.SANDBOX, created.id()).orElseThrow();
        var state = saved.snapshot();
        var original = state.options().getFirst();
        var configuration = new OptionConfiguration(null, null,
                new com.example.demo.getyourguide.internal.domain.product.schedule.OptionSchedulePolicy.RestrictSourceDepartures(
                        Set.of(LocalTime.of(14, 0), LocalTime.of(8, 0)), List.of()), null,
                new com.example.demo.getyourguide.internal.domain.product.pricing.RetailPricingPolicy.FromSource(Currency.EUR,
                        new BigDecimal("10"), java.math.RoundingMode.HALF_UP), null, null, null);
        var configured = new GygOption.State(original.id(), original.supplierProductId(), original.title(), original.description(),
                original.state(), 1, original.mapping(), configuration, original.remoteOption(), original.remoteConnectionState());
        new org.springframework.transaction.support.TransactionTemplate(new DataSourceTransactionManager(dataSource))
                .executeWithoutResult(status -> products.save(GygProduct.restore(new GygProduct.State(state.id(), state.environment(), state.content(), state.state(),
                        state.remoteActivity(), List.of(configured), state.audit(), state.transitions()), saved.version())));
        var detail = queries.find(ChannelEnvironment.SANDBOX, created.id()).orElseThrow();
        assertThat(detail.content().title()).isEqualTo(text("Cairo", "Kairo"));
        assertThat(detail.content().mediaIds()).containsExactly(MEDIA);
        assertThat(detail.options().getFirst().configuration().scheduleMode()).isEqualTo("RESTRICT_SOURCE");
        assertThat(detail.options().getFirst().configuration().startTimes()).containsExactly(LocalTime.of(8, 0), LocalTime.of(14, 0));
        assertThat(detail.options().getFirst().configuration().pricingMode()).isEqualTo("FROM_SOURCE");
        assertThat(detail.options().getFirst().configuration().inventoryConfigured()).isFalse();
    }

    @Test void productListHandlesEmptyDatabaseAndRejectsUnboundedPages() {
        var queries = new JdbcGygProductQueries(dataSource);
        assertThat(queries.list(new com.example.demo.getyourguide.internal.queries.GygProductQueries.Query(null, 0, 20)).total()).isZero();
        assertThatThrownBy(() -> new com.example.demo.getyourguide.internal.queries.GygProductQueries.Query(null, -1, 20))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new com.example.demo.getyourguide.internal.queries.GygProductQueries.Query(null, 0, 101))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test void editContentPreservesChildrenAndCreationAuditSupportsNoOpAndReplay() {
        var created = handler.execute(new CreateProductFromExcursionUseCase.Command(context("edit-create"),
                draft(null, null, List.of(option(SOURCE, AREA))))).getSuccess().orElseThrow();
        var content = new ProductContent(text("Updated", "Geändert"), text("", "Text"), List.of(MEDIA));
        var command = new EditProductContentUseCase.Command(context("edit-content"), created.id(), created.version(), content);
        var edited = editor.execute(command).getSuccess().orElseThrow();
        assertThat(edited.version()).isEqualTo(1);
        assertThat(edited.content()).isEqualTo(content);
        assertThat(edited.options()).isEqualTo(created.options());
        var audit = products.findById(ChannelEnvironment.SANDBOX, created.id()).orElseThrow().snapshot().audit();
        assertThat(audit.createdAt()).isEqualTo(Instant.parse("2026-09-08T12:00:00Z"));
        assertThat(audit.updatedAt()).isEqualTo(Instant.parse("2026-09-09T12:00:00Z"));
        sources.clear();
        assertThat(editor.execute(command).getSuccess()).contains(edited);
        var noop = editor.execute(new EditProductContentUseCase.Command(context("edit-noop"), created.id(), edited.version(), content)).getSuccess().orElseThrow();
        assertThat(noop.version()).isEqualTo(edited.version());
        assertThat(editor.execute(new EditProductContentUseCase.Command(context("stale"), created.id(), 0, ProductContent.empty())).fold(value -> { throw new AssertionError("Expected failure"); }, Failure::kind)).isEqualTo(FailureKind.VERSION_CONFLICT);
        assertThat(editor.execute(new EditProductContentUseCase.Command(context("edit-content"), created.id(), 1, ProductContent.empty())).fold(value -> { throw new AssertionError("Expected failure"); }, Failure::kind)).isEqualTo(FailureKind.IDEMPOTENCY_CONFLICT);
        assertThat(editor.execute(new EditProductContentUseCase.Command(context("foreign-media"), created.id(), 1,
                new ProductContent(null, null, List.of(UUID.randomUUID())))).fold(value -> { throw new AssertionError("Expected failure"); }, Failure::kind)).isEqualTo(FailureKind.INVALID_INPUT);
        assertThat(products.findById(ChannelEnvironment.SANDBOX, created.id()).orElseThrow().version()).isEqualTo(1);
    }

    @Test void addingOptionsToAnEmptyProductUsesSourceRulesAndPreventsOverlaps() {
        var created = handler.execute(new CreateDraftProductUseCase.Command(context("add-create"), Optional.empty())).getSuccess().orElseThrow();
        var input = grouped(PickupGroup.PricingPolicy.HIGHEST_PRICE, List.of(AREA, NORTH)).options().getFirst();
        var command = new AddDraftOptionUseCase.Command(context("add-group"), created.id(), 0, input);
        var added = editor.execute(command).getSuccess().orElseThrow();
        assertThat(added.options()).hasSize(1);
        assertThat(added.options().getFirst().mapping().attendance().pickupGroup().transferAmount()).isEqualByComparingTo("70");
        assertThat(editor.execute(command).getSuccess()).contains(added);
        assertThat(editor.execute(new AddDraftOptionUseCase.Command(context("overlap"), created.id(), 1, option(SOURCE, AREA))).fold(value -> { throw new AssertionError("Expected failure"); }, Failure::kind)).isEqualTo(FailureKind.INVALID_INPUT);
        var second = editor.execute(new AddDraftOptionUseCase.Command(context("second-source"), created.id(), 1, option(SECOND, null))).getSuccess().orElseThrow();
        assertThat(second.options()).hasSize(2);
        assertThat(second.options().getFirst()).isEqualTo(added.options().getFirst());
        assertThat(second.content()).isEqualTo(created.content());
        assertThat(jdbc.queryForObject("select count(*) from gyg_admin_product_commands where command_key='overlap'", Integer.class)).isZero();
    }

    @Test void wordingChangesOnlyOneOptionAndRejectsWrongOwnerAndOverlongText() {
        var created = handler.execute(new CreateProductFromExcursionUseCase.Command(context("wording-create"),
                draft(null, null, List.of(option(SOURCE, AREA), option(SOURCE, null))))).getSuccess().orElseThrow();
        UUID optionId = created.options().getFirst().id();
        var result = editor.execute(new EditDraftOptionContentUseCase.Command(context("wording"), created.id(), optionId, 0,
                text("Edited", "Geändert"), text("Description", "Beschreibung"))).getSuccess().orElseThrow();
        assertThat(result.options().getFirst().id()).isEqualTo(optionId);
        assertThat(result.options().getFirst().supplierProductId()).isEqualTo(created.options().getFirst().supplierProductId());
        assertThat(result.options().getFirst().mapping()).isEqualTo(created.options().getFirst().mapping());
        assertThat(result.options().get(1)).isEqualTo(created.options().get(1));
        assertThat(result.content()).isEqualTo(created.content());
        assertThat(editor.execute(new EditDraftOptionContentUseCase.Command(context("wrong-child"), created.id(), UUID.randomUUID(), 1,
                text("Wrong", ""), null)).fold(value -> { throw new AssertionError("Expected failure"); }, Failure::kind)).isEqualTo(FailureKind.NOT_FOUND);
        assertThat(editor.execute(new EditDraftOptionContentUseCase.Command(context("long-wording"), created.id(), optionId, 1,
                text("X".repeat(301), ""), null)).fold(value -> { throw new AssertionError("Expected failure"); }, Failure::kind)).isEqualTo(FailureKind.INVALID_INPUT);
        assertThat(products.findById(ChannelEnvironment.SANDBOX, created.id()).orElseThrow().version()).isEqualTo(1);
    }

    @Test void removalReleasesMembershipAndRetryCannotRemoveTheReplacement() {
        var created = handler.execute(new CreateProductFromExcursionUseCase.Command(context("remove-create"),
                draft(null, null, List.of(option(SOURCE, AREA))))).getSuccess().orElseThrow();
        var original = created.options().getFirst();
        var command = new RemoveDraftOptionUseCase.Command(context("remove"), created.id(), original.id(), 0);
        var removed = editor.execute(command).getSuccess().orElseThrow();
        assertThat(removed.options()).isEmpty();
        assertThat(products.findBySupplierProductId(ChannelEnvironment.SANDBOX, original.supplierProductId())).isEmpty();
        var added = editor.execute(new AddDraftOptionUseCase.Command(context("re-add"), created.id(), 1, option(SOURCE, AREA))).getSuccess().orElseThrow();
        assertThat(added.options().getFirst().id()).isNotEqualTo(original.id());
        assertThat(editor.execute(command).getSuccess()).contains(removed);
        assertThat(products.findById(ChannelEnvironment.SANDBOX, created.id()).orElseThrow().snapshot().options()).hasSize(1);
    }

    @Test void splitRequiresExactAreasPreservesDescriptionAndReplaysTheSameNewIds() {
        var input = grouped(PickupGroup.PricingPolicy.HIGHEST_PRICE, List.of(AREA, NORTH));
        var created = handler.execute(new CreateProductFromExcursionUseCase.Command(context("split-create"), input)).getSuccess().orElseThrow();
        var optionId = created.options().getFirst().id();
        var wording = editor.execute(new EditDraftOptionContentUseCase.Command(context("split-description"), created.id(), optionId, 0,
                text("Group", "Gruppe"), text("Keep", "Behalten"))).getSuccess().orElseThrow();
        var titles = List.of(new SplitDraftPickupOptionUseCase.AreaTitle(AREA, text("South", "Süd")),
                new SplitDraftPickupOptionUseCase.AreaTitle(NORTH, text("North", "Nord")));
        assertThat(editor.execute(new SplitDraftPickupOptionUseCase.Command(context("partial-split"), created.id(), optionId, 1,
                titles.subList(0, 1))).fold(value -> { throw new AssertionError("Expected failure"); }, Failure::kind)).isEqualTo(FailureKind.INVALID_INPUT);
        assertThat(products.findById(ChannelEnvironment.SANDBOX, created.id()).orElseThrow().version()).isEqualTo(1);
        var command = new SplitDraftPickupOptionUseCase.Command(context("split"), created.id(), optionId, wording.version(), titles);
        var split = editor.execute(command).getSuccess().orElseThrow();
        assertThat(split.version()).isEqualTo(2);
        assertThat(split.options()).hasSize(2).allSatisfy(option -> {
            assertThat(option.id()).isNotEqualTo(optionId);
            assertThat(option.description()).isEqualTo(text("Keep", "Behalten"));
            assertThat(option.mapping().attendance().kind()).isEqualTo(DraftAttendance.Kind.PICKUP);
        });
        sources.clear();
        assertThat(editor.execute(command).getSuccess()).contains(split);
    }

    @Test void concurrentDistinctEditsOfTheSameVersionHaveOnlyOneWinner() throws Exception {
        var created = handler.execute(new CreateDraftProductUseCase.Command(context("race-create"), Optional.empty())).getSuccess().orElseThrow();
        try (var executor = Executors.newFixedThreadPool(2)) {
            var tasks = List.of("first", "second").stream().map(name -> (Callable<com.example.demo.shared.domain.Result<ProductView, Failure>>) () ->
                    editor.execute(new EditProductContentUseCase.Command(context("edit-" + name), created.id(), 0,
                            new ProductContent(text(name, name), null, List.of())))).toList();
            var results = executor.invokeAll(tasks).stream().map(future -> { try { return future.get(); } catch (Exception failure) { throw new RuntimeException(failure); } }).toList();
            assertThat(results.stream().filter(result -> result.getSuccess().isPresent()).count()).isEqualTo(1);
            assertThat(results.stream().filter(result -> result.isFailure()).map(result -> result.fold(value -> null, Failure::kind)).toList()).containsExactly(FailureKind.VERSION_CONFLICT);
            assertThat(products.findById(ChannelEnvironment.SANDBOX, created.id()).orElseThrow().version()).isEqualTo(1);
        }
    }

    @Test void editsRejectWrongEnvironmentAndNonDraftOwnerWithoutChangingIt() {
        var created = handler.execute(new CreateDraftProductUseCase.Command(context("state-create"), Optional.empty())).getSuccess().orElseThrow();
        var production = new AdminContext(ChannelEnvironment.PRODUCTION, ACTOR, Optional.of("wrong-env"));
        assertThat(editor.execute(new EditProductContentUseCase.Command(production, created.id(), 0, ProductContent.empty())).fold(value -> { throw new AssertionError("Expected failure"); }, Failure::kind)).isEqualTo(FailureKind.NOT_FOUND);
        var saved = products.findById(ChannelEnvironment.SANDBOX, created.id()).orElseThrow();
        var state = saved.snapshot();
        new org.springframework.transaction.support.TransactionTemplate(new DataSourceTransactionManager(dataSource)).executeWithoutResult(status ->
                products.save(GygProduct.restore(new GygProduct.State(state.id(), state.environment(), state.content(), ProductState.ARCHIVED,
                        state.remoteActivity(), state.options(), state.audit(), state.transitions()), saved.version())));
        assertThat(editor.execute(new EditProductContentUseCase.Command(context("archived"), created.id(), 1, ProductContent.empty())).fold(value -> { throw new AssertionError("Expected failure"); }, Failure::kind)).isEqualTo(FailureKind.INVALID_STATE);
    }

    static Draft grouped(PickupGroup.PricingPolicy policy, List<UUID> areas) {
        return draft(null, null, List.of(new OptionInput(SOURCE, null, text("Marsa Alam", "Marsa Alam"), null,
                new PickupGroupInput(areas, policy))));
    }

    static AdminContext context(String key) { return new AdminContext(ChannelEnvironment.SANDBOX, ACTOR, Optional.of(key)); }
    static Translated<String> text(String english, String german) { return new Translated<>(Map.of(Language.ENGLISH, english, Language.GERMAN, german)); }
    static ProductSourceGateway.Source source(UUID id) {
        return new ProductSourceGateway.Source(id, text("Cairo", "Kairo"), text("Description", "Beschreibung"),
                List.of(MEDIA), false, true, "Museum entrance", List.of(new ProductSourceGateway.Transfer(RULE, AREA, CITY, Currency.EUR, new BigDecimal("50"), 30, 45),
                        new ProductSourceGateway.Transfer(UUID.randomUUID(), NORTH, CITY, Currency.EUR, new BigDecimal("70"), 60, 90)));
    }
    static OptionInput option(UUID id, UUID area) { return new OptionInput(id, area, text("Option", "Variante"), null); }
    static Draft draft(CopySelection copy, ContentOverrides content, List<OptionInput> options) {
        return new Draft(Mode.FROM_EXCURSION, SOURCE, copy, content, options);
    }

    @Test void operatingRulesPersistWithRetriesAndPreserveSiblingIdentity() {
        var created=handler.execute(new CreateProductFromExcursionUseCase.Command(context("rules-create"),draft(null,null,List.of(option(SOURCE,AREA),option(SOURCE,NORTH))))).getSuccess().orElseThrow();
        var id=created.options().getFirst().id();
        var rules=new ConfigureOptionRulesHandler(editor,sourceId->Optional.ofNullable(sources.get(sourceId)),
            sourceId->Optional.of(new com.example.demo.getyourguide.internal.application.ports.OptionPricingSourceGateway.Source(Currency.EUR,false,8,true)),testConfiguration(),Clock.systemUTC());
        var attendance=new ConfigureOptionAttendanceUseCase.Command(context("attendance"),created.id(),id,0);
        var saved=rules.execute(attendance).getSuccess().orElseThrow();assertThat(saved.version()).isEqualTo(1);
        assertThat(rules.execute(attendance).getSuccess().orElseThrow()).isEqualTo(saved);
        var child=new com.example.demo.getyourguide.internal.domain.product.ticketing.CategoryDefinition(com.example.demo.getyourguide.internal.domain.product.ticketing.TicketCategory.CHILD,
            new com.example.demo.getyourguide.internal.domain.product.ticketing.AgeRange(7,17),new com.example.demo.getyourguide.internal.domain.shared.QuantityRange(0,20),com.example.demo.getyourguide.internal.domain.product.ticketing.SourceFare.CHILD_BY_AGE);
        var invalid=new com.example.demo.getyourguide.internal.domain.product.ticketing.TicketingPolicy.Individual(List.of(child),new com.example.demo.getyourguide.internal.domain.shared.QuantityRange(1,20));
        assertThat(rules.execute(new ConfigureOptionTicketingUseCase.Command(context("young-child"),created.id(),id,1,invalid)).fold(x->null,Failure::kind)).isEqualTo(FailureKind.INVALID_INPUT);
        var adult=new com.example.demo.getyourguide.internal.domain.product.ticketing.CategoryDefinition(com.example.demo.getyourguide.internal.domain.product.ticketing.TicketCategory.ADULT,
            new com.example.demo.getyourguide.internal.domain.product.ticketing.AgeRange(18,120),new com.example.demo.getyourguide.internal.domain.shared.QuantityRange(1,20),com.example.demo.getyourguide.internal.domain.product.ticketing.SourceFare.ADULT);
        var tickets=new com.example.demo.getyourguide.internal.domain.product.ticketing.TicketingPolicy.Individual(List.of(adult),new com.example.demo.getyourguide.internal.domain.shared.QuantityRange(1,20));
        assertThat(rules.execute(new ConfigureOptionTicketingUseCase.Command(context("tickets"),created.id(),id,1,tickets)).getSuccess().orElseThrow().version()).isEqualTo(2);
        var terms=new com.example.demo.getyourguide.internal.domain.shared.ChannelBookingTerms("test-policy","Test cancellation terms",true);
        assertThat(rules.execute(new ConfigureOptionBookingTermsUseCase.Command(context("terms"),created.id(),id,2,terms)).getSuccess().orElseThrow().version()).isEqualTo(3);
        var state=products.findById(ChannelEnvironment.SANDBOX,created.id()).orElseThrow().snapshot();
        assertThat(state.options().getFirst().configuration().ticketing()).isEqualTo(tickets);
        assertThat(state.options().getFirst().configuration().bookingTerms()).isEqualTo(terms);
        assertThat(state.options().getFirst().configuration().attendance()).isInstanceOf(com.example.demo.getyourguide.internal.domain.product.attendance.Attendance.PickupZoneGroup.class);
        assertThat(state.options().get(1).configuration()).isNull();assertThat(state.options().getFirst().supplierProductId()).isEqualTo(created.options().getFirst().supplierProductId());
        assertThat(rules.execute(new ConfigureOptionBookingTermsUseCase.Command(context("terms-noop"),created.id(),id,3,terms)).getSuccess().orElseThrow().version()).isEqualTo(3);
        assertThat(rules.execute(new ConfigureOptionBookingTermsUseCase.Command(context("terms-stale"),created.id(),id,0,terms)).fold(x->null,Failure::kind)).isEqualTo(FailureKind.VERSION_CONFLICT);
        assertThat(new JdbcGygProductQueries(dataSource).find(ChannelEnvironment.SANDBOX,created.id()).orElseThrow().options().getFirst().configuration().bookingTermsConfigured()).isTrue();
        var catalogSource=new com.example.demo.getyourguide.internal.application.ports.OptionPricingSourceGateway.Source(Currency.EUR,false,8,true,1,20,
            List.of(new com.example.demo.getyourguide.internal.application.ports.OptionPricingSourceGateway.ChildPolicy("BOTH",List.of(new com.example.demo.getyourguide.internal.application.ports.OptionPricingSourceGateway.ChildBand(0,11,70)))));
        var catalogRules=new ConfigureOptionRulesHandler(editor,sourceId->Optional.ofNullable(sources.get(sourceId)),sourceId->Optional.of(catalogSource),testConfiguration(),Clock.systemUTC());
        var proposal=CatalogTicketingMapper.derive(catalogSource,true);
        var derived=new com.example.demo.getyourguide.internal.domain.product.ticketing.TicketingPolicy.Individual(proposal.bands().stream().map(b->new com.example.demo.getyourguide.internal.domain.product.ticketing.CategoryDefinition(b.category(),b.ages(),new com.example.demo.getyourguide.internal.domain.shared.QuantityRange(0,20),b.sourceFare())).toList(),proposal.participants(),true);
        var command=new ConfigureOptionTicketingUseCase.Command(context("catalog-tickets"),created.id(),id,3,derived,proposal.fingerprint());
        var applied=catalogRules.execute(command).getSuccess().orElseThrow();assertThat(applied.version()).isEqualTo(4);
        assertThat(catalogRules.execute(command).getSuccess().orElseThrow()).isEqualTo(applied);
        assertThat(products.findById(ChannelEnvironment.SANDBOX,created.id()).orElseThrow().snapshot().options().getFirst().configuration().ticketing()).isEqualTo(derived);
        assertThat(new JdbcGygProductQueries(dataSource).find(ChannelEnvironment.SANDBOX,created.id()).orElseThrow().options().getFirst().configuration().ticketingSource()).isEqualTo("FROM_CATALOG");
        assertThat(catalogRules.execute(new ConfigureOptionTicketingUseCase.Command(context("catalog-noop"),created.id(),id,4,derived,proposal.fingerprint())).getSuccess().orElseThrow().version()).isEqualTo(4);

    }

    private static com.example.demo.getyourguide.internal.domain.configuration.GygConfigurationRepository testConfiguration() {
        return new com.example.demo.getyourguide.internal.domain.configuration.GygConfigurationRepository() {
            public java.util.Optional<com.example.demo.getyourguide.internal.domain.configuration.GygConfiguration> find(com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment env) {
                return java.util.Optional.of(new com.example.demo.getyourguide.internal.domain.configuration.GygConfiguration(env,0,new java.math.BigDecimal("20"),0,java.util.UUID.randomUUID(),java.time.Instant.now()));
            }
            public com.example.demo.getyourguide.internal.domain.configuration.GygConfiguration save(com.example.demo.getyourguide.internal.domain.configuration.GygConfiguration c,long v) { throw new UnsupportedOperationException(); }
        };
    }
}
