package com.example.demo.getyourguide.internal.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.getyourguide.internal.domain.booking.*;
import com.example.demo.getyourguide.internal.domain.inventory.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.attendance.Attendance;
import com.example.demo.getyourguide.internal.domain.product.connection.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.*;
import com.example.demo.getyourguide.internal.domain.product.schedule.OptionSchedulePolicy;
import com.example.demo.getyourguide.internal.domain.product.ticketing.*;
import com.example.demo.getyourguide.internal.domain.reservation.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.language.Language;
import java.math.RoundingMode;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;

/** Real PostgreSQL tests isolated from the application database; all test data dies with this container. */
class GygRepositoriesIntegrationTest {
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");
    private static DriverManagerDataSource dataSource;
    private TransactionTemplate tx;
    private GygProductRepository products;
    private GygInventoryDayRepository inventory;
    private GygReservationRepository reservations;
    private GygBookingRepository bookings;
    private static final ChannelEnvironment ENV = ChannelEnvironment.SANDBOX;
    private static final Instant NOW = Instant.parse("2026-09-08T10:00:00Z");
    private static final LocalDate DATE = LocalDate.of(2026, 9, 10);
    private static final ZoneId ZONE = ZoneId.of("Africa/Cairo");
    private static final UUID POOL = UUID.randomUUID();
    private static final UUID SOURCE = UUID.randomUUID();

    private static Translated<String> text(String value) { return new Translated<>(Map.of(Language.ENGLISH, value)); }

    @BeforeAll
    static void database() {
        POSTGRES.start();
        dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        new ResourceDatabasePopulator(new ClassPathResource(
                "db/migration/V26__getyourguide_domain_repositories.sql")).execute(dataSource);
    }

    @AfterAll
    static void stopDatabase() { POSTGRES.stop(); }

    @BeforeEach
    void repositories() {
        new JdbcTemplate(dataSource).execute("truncate gyg_domain_bookings, gyg_domain_reservations, "
                + "gyg_domain_inventory_days, gyg_domain_option_keys, gyg_domain_products");
        tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        var store = new JdbcAggregateStore(dataSource);
        products = new GygProductRepositoryAdapter(store);
        inventory = new GygInventoryDayRepositoryAdapter(store);
        reservations = new GygReservationRepositoryAdapter(store);
        bookings = new GygBookingRepositoryAdapter(store);
    }

    @Test
    void productRoundTripPreservesOwnedOptionsAllPoliciesAndMultipleStarts() {
        GygProduct original = product(ENV, UUID.randomUUID(), "cairo");
        GygProduct saved = tx.execute(status -> products.save(original));
        assertThat(saved.version()).isZero();
        assertThat(original.version()).isEqualTo(-1);
        var loaded = products.findById(ENV, saved.snapshot().id()).orElseThrow();
        assertThat(loaded.snapshot()).isEqualTo(original.snapshot());
        assertThat(products.findBySupplierProductId(ENV, new SupplierProductId("cairo-a")).orElseThrow().snapshot())
                .isEqualTo(original.snapshot());
        assertThat(products.findByRemoteOptionId(ENV, 101).orElseThrow().snapshot()).isEqualTo(original.snapshot());
        assertThat(products.findByExcursionId(ENV, SOURCE, 10)).hasSize(1);
        assertThatThrownBy(() -> loaded.snapshot().options().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void incompleteDraftCanRoundTrip() {
        var draft = GygProduct.restore(new GygProduct.State(UUID.randomUUID(), ENV, null,
                ProductState.DRAFT, null, List.of(), null, List.of()), -1);
        var saved = tx.execute(status -> products.save(draft));
        assertThat(products.findById(ENV, saved.snapshot().id()).orElseThrow().snapshot()).isEqualTo(draft.snapshot());
    }

    @Test
    void sameIdsAndReferencesAreIsolatedAcrossEnvironments() {
        UUID id = UUID.randomUUID();
        tx.executeWithoutResult(status -> {
            products.save(product(ENV, id, "shared"));
            products.save(product(ChannelEnvironment.PRODUCTION, id, "shared"));
        });
        assertThat(products.findById(ChannelEnvironment.CERTIFICATION, id)).isEmpty();
        assertThat(products.findBySupplierProductId(ENV, new SupplierProductId("shared-a"))
                .orElseThrow().snapshot().environment()).isEqualTo(ENV);
        assertThat(products.findBySupplierProductId(ChannelEnvironment.PRODUCTION, new SupplierProductId("shared-a"))
                .orElseThrow().snapshot().environment()).isEqualTo(ChannelEnvironment.PRODUCTION);
        var hold = hold(ENV, UUID.randomUUID(), "shared-hold", "remote", ReservationState.HELD, NOW);
        var other = hold(ChannelEnvironment.PRODUCTION, hold.snapshot().id(), "shared-hold", "remote", ReservationState.HELD, NOW);
        tx.executeWithoutResult(status -> { reservations.save(hold); reservations.save(other); });
        assertThat(reservations.findByReference(ChannelEnvironment.CERTIFICATION, hold.snapshot().reference())).isEmpty();
        assertThat(reservations.findByReference(ENV, hold.snapshot().reference()).orElseThrow().snapshot()).isEqualTo(hold.snapshot());
        assertThat(reservations.findByReference(ChannelEnvironment.PRODUCTION, hold.snapshot().reference())
                .orElseThrow().snapshot()).isEqualTo(other.snapshot());
    }

    @Test
    void duplicateOptionIdentityRollsBackBothOwnerAndLookupReplacement() {
        var first = tx.execute(status -> products.save(product(ENV, UUID.randomUUID(), "first")));
        // Use different remote IDs so the supplier-product constraint is the failing constraint.
        var secondOriginal = productWithOptions(UUID.randomUUID(), List.of(option("second", 303, false)));
        var second = tx.execute(status -> products.save(secondOriginal));
        var s = second.snapshot();
        var conflicting = GygProduct.restore(new GygProduct.State(s.id(), s.environment(), s.content(), s.state(),
                s.remoteActivity(), List.of(option("first-a", 404, false)), s.audit(), s.transitions()), second.version());
        assertThatThrownBy(() -> tx.execute(status -> products.save(conflicting)))
                .isInstanceOf(GygRepositoryConflictException.class);
        assertThat(products.findById(ENV, second.snapshot().id()).orElseThrow().snapshot()).isEqualTo(second.snapshot());
        assertThat(products.findBySupplierProductId(ENV, new SupplierProductId("second"))).isPresent();
        assertThat(products.findBySupplierProductId(ENV, new SupplierProductId("first-a")).orElseThrow().snapshot().id())
                .isEqualTo(first.snapshot().id());
    }

    @Test
    void staleWriteAndDuplicateInsertNeverOverwriteStoredState() {
        var original = product(ENV, UUID.randomUUID(), "versions");
        var first = tx.execute(status -> products.save(original));
        var stale = products.findById(ENV, first.snapshot().id()).orElseThrow();
        var advanced = tx.execute(status -> products.save(first));
        assertThat(advanced.version()).isEqualTo(1);
        assertThatThrownBy(() -> tx.execute(status -> products.save(stale)))
                .isInstanceOf(GygRepositoryConflictException.class);
        assertThatThrownBy(() -> tx.execute(status -> products.save(original)))
                .isInstanceOf(GygRepositoryConflictException.class);
        assertThat(products.findById(ENV, first.snapshot().id()).orElseThrow().version()).isEqualTo(1);
    }

    @Test
    void inventoryRoundTripsBothBucketPoliciesAndOwnedClaims() {
        for (boolean perDeparture : List.of(false, true)) {
            var id = new InventoryDayId(ENV, POOL, perDeparture ? DATE.plusDays(1) : DATE);
            InventoryBucketReference bucket = perDeparture
                    ? new InventoryBucketReference.DepartureBucket(id, LocalTime.of(2, 0))
                    : new InventoryBucketReference.DayPool(id);
            CapacityPolicy capacity = perDeparture
                    ? new CapacityPolicy.PerDeparture(Map.of(LocalTime.of(2, 0), 10, LocalTime.of(3, 0), 12))
                    : new CapacityPolicy.Pooled(10);
            var claim = new InventoryClaim.State(UUID.randomUUID(), UUID.randomUUID(), null, bucket, 2,
                    NOW.plusSeconds(3600), ClaimState.HELD);
            var day = GygInventoryDay.restore(new GygInventoryDay.State(id, ZONE, CapacityUnit.PERSON,
                    capacity, List.of(claim)), -1);
            var saved = tx.execute(status -> inventory.save(day));
            assertThat(inventory.findById(id).orElseThrow().snapshot()).isEqualTo(day.snapshot());
            var lockedDay = tx.execute(status -> inventory.findByIdForUpdate(id).orElseThrow().snapshot());
            assertThat(lockedDay).isEqualTo(day.snapshot());
            assertThat(tx.execute(status -> inventory.save(saved)).version()).isEqualTo(1);
            assertThatThrownBy(() -> tx.execute(status -> inventory.save(saved)))
                    .isInstanceOf(GygRepositoryConflictException.class);
        }
        assertThat(inventory.findByPool(ENV, POOL, DATE, DATE.plusDays(1), 10)).hasSize(2);
        assertThat(inventory.findByPool(ChannelEnvironment.PRODUCTION, POOL, DATE, DATE.plusDays(1), 10)).isEmpty();
    }

    @Test
    void expiryQueryIsBoundedAndExcludesConsumedHoldsAndOtherEnvironments() {
        var due = hold(ENV, UUID.randomUUID(), "due", "g1", ReservationState.HELD, NOW);
        tx.executeWithoutResult(status -> {
            reservations.save(due);
            reservations.save(hold(ENV, UUID.randomUUID(), "future", "g2", ReservationState.HELD, NOW.plusSeconds(1)));
            reservations.save(hold(ENV, UUID.randomUUID(), "consumed", "g3", ReservationState.CONSUMED, NOW));
            reservations.save(hold(ChannelEnvironment.PRODUCTION, UUID.randomUUID(), "other", "g4", ReservationState.HELD, NOW));
        });
        assertThat(reservations.findById(ENV, due.snapshot().id()).orElseThrow().snapshot()).isEqualTo(due.snapshot());
        assertThat(reservations.findExpiredHoldIds(ENV, NOW, 1)).containsExactly(due.snapshot().id());
        assertThatThrownBy(() -> reservations.findExpiredHoldIds(ENV, NOW, 0)).isInstanceOf(IllegalArgumentException.class);
        var loaded = reservations.findByReference(ENV, due.snapshot().reference()).orElseThrow();
        assertThat(tx.execute(status -> reservations.save(loaded)).version()).isEqualTo(1);
        assertThatThrownBy(() -> tx.execute(status -> reservations.save(loaded)))
                .isInstanceOf(GygRepositoryConflictException.class);
    }

    @Test
    void bookingSnapshotsAndTicketsSurviveReloadAndAmendmentsReuseRemoteReference() {
        var firstHold = hold(ENV, UUID.randomUUID(), "r1", "same-remote", ReservationState.CONSUMED, NOW);
        var secondHold = hold(ENV, UUID.randomUUID(), "r2", "same-remote", ReservationState.CONSUMED, NOW);
        var first = booking(firstHold, "b1");
        var second = booking(secondHold, "b2");
        tx.executeWithoutResult(status -> {
            reservations.save(firstHold);
            reservations.save(secondHold);
            bookings.save(first);
            bookings.save(second);
        });
        var reloaded = bookings.findByReference(ENV, first.snapshot().reference()).orElseThrow();
        assertThat(reloaded.snapshot()).isEqualTo(first.snapshot());
        assertThat(bookings.findByReservationId(ENV, firstHold.snapshot().id()).orElseThrow().snapshot()).isEqualTo(first.snapshot());
        assertThat(bookings.findByGygBookingReference(ENV, "same-remote", 10)).hasSize(2);
        assertThat(bookings.findByGygBookingReference(ChannelEnvironment.PRODUCTION, "same-remote", 10)).isEmpty();
        assertThatThrownBy(() -> tx.execute(status -> bookings.save(booking(firstHold, "duplicate-consumption"))))
                .isInstanceOf(GygRepositoryConflictException.class);
        assertThat(tx.execute(status -> bookings.save(reloaded)).version()).isEqualTo(1);
        assertThatThrownBy(() -> tx.execute(status -> bookings.save(reloaded)))
                .isInstanceOf(GygRepositoryConflictException.class);
    }

    @Test
    void callerTransactionRollsBackProductInventoryHoldAndBookingTogether() {
        var product = product(ENV, UUID.randomUUID(), "rollback");
        var hold = hold(ENV, UUID.randomUUID(), "rollback-r", "rollback-g", ReservationState.CONSUMED, NOW);
        var booking = booking(hold, "rollback-b");
        var day = GygInventoryDay.restore(new GygInventoryDay.State(new InventoryDayId(ENV, POOL, DATE), ZONE,
                CapacityUnit.PERSON, new CapacityPolicy.Pooled(10), List.of()), -1);
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            products.save(product);
            inventory.save(day);
            reservations.save(hold);
            bookings.save(booking);
            throw new IllegalStateException("Force rollback");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(products.findById(ENV, product.snapshot().id())).isEmpty();
        assertThat(products.findBySupplierProductId(ENV, new SupplierProductId("rollback-a"))).isEmpty();
        assertThat(inventory.findById(day.snapshot().id())).isEmpty();
        assertThat(reservations.findById(ENV, hold.snapshot().id())).isEmpty();
        assertThat(bookings.findById(ENV, booking.snapshot().id())).isEmpty();
    }

    @Test
    void writesAndLocksRequireReadWriteTransactionAndLocksRemainHeldUntilCompletion() throws Exception {
        var product = product(ENV, UUID.randomUUID(), "locking");
        assertThatThrownBy(() -> products.save(product)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> products.findByIdForUpdate(ENV, product.snapshot().id()))
                .isInstanceOf(IllegalStateException.class);
        tx.executeWithoutResult(status -> products.save(product));
        var readOnly = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        readOnly.setReadOnly(true);
        assertThatThrownBy(() -> readOnly.execute(status -> products.findByIdForUpdate(ENV, product.snapshot().id())))
                .isInstanceOf(IllegalStateException.class);

        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<?> owner = executor.submit(() -> tx.executeWithoutResult(status -> {
                products.findByIdForUpdate(ENV, product.snapshot().id()).orElseThrow();
                locked.countDown();
                try {
                    if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Lock test timed out");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
            }));
            try {
                assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
                assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
                    new JdbcTemplate(dataSource).execute("set local lock_timeout = '200ms'");
                    products.findByIdForUpdate(ENV, product.snapshot().id());
                })).isInstanceOf(CannotAcquireLockException.class);
            } finally {
                release.countDown();
            }
            owner.get(10, TimeUnit.SECONDS);
        }
        var afterRelease = tx.execute(status -> products.findByIdForUpdate(ENV, product.snapshot().id()));
        assertThat(afterRelease).isPresent();
    }

    private static GygProduct product(ChannelEnvironment environment, UUID id, String prefix) {
        return GygProduct.restore(new GygProduct.State(id, environment,
                new ProductContent(text("Cairo"), text("Pyramids and museum"), List.of(UUID.randomUUID())),
                ProductState.DRAFT, null, List.of(option(prefix + "-a", 101, false), option(prefix + "-b", 202, true)),
                new AuditTrail(UUID.randomUUID(), NOW, UUID.randomUUID(), NOW), List.of()), -1);
    }

    private static GygProduct productWithOptions(UUID id, List<GygOption.State> options) {
        return GygProduct.restore(new GygProduct.State(id, ENV, new ProductContent(text("Cairo"), text(""), List.of()),
                ProductState.DRAFT, null, options, null, List.of()), -1);
    }

    private static GygOption.State option(String reference, long remoteId, boolean alternative) {
        Attendance attendance = alternative
                ? new Attendance.PickupZoneGroup("Makadi", List.of(new Attendance.PickupArea(UUID.randomUUID(), UUID.randomUUID())))
                : new Attendance.MeetingPoint("Hurghada");
        OptionSchedulePolicy schedule = alternative ? new OptionSchedulePolicy.InheritSourceDepartures()
                : new OptionSchedulePolicy.RestrictSourceDepartures(Set.of(LocalTime.of(2, 0), LocalTime.of(3, 0)),
                        List.of(new DateRange(DATE, DATE.plusDays(30))));
        TicketingPolicy tickets = alternative ? new TicketingPolicy.Group(new QuantityRange(1, 6), new QuantityRange(1, 2))
                : new TicketingPolicy.Individual(List.of(new CategoryDefinition(TicketCategory.ADULT, new AgeRange(18, 99),
                        new QuantityRange(1, 10), SourceFare.ADULT)), new QuantityRange(1, 10));
        RetailPricingPolicy prices = alternative
                ? new RetailPricingPolicy.FromSource(Currency.EUR, new BigDecimal("20.5"), RoundingMode.HALF_UP)
                : new RetailPricingPolicy.Managed(Currency.EUR,
                        List.of(new CategoryRetailPrice(TicketCategory.ADULT, money(), null)));
        var config = new OptionConfiguration(attendance, new LanguageSelection("en"), schedule, tickets, prices,
                new InventoryBinding(POOL, CapacityUnit.PERSON, CapacityConsumption.PER_PARTICIPANT),
                SourceEligibilityPolicy.REQUIRE_STOREFRONT_LIVE, new ChannelBookingTerms("flex", "24 hours", true));
        return new GygOption.State(UUID.randomUUID(), new SupplierProductId(reference), text("Option"), text("Description"),
                OptionState.DRAFT, 1, new ExcursionMapping(SOURCE), config,
                new RemoteOptionLink(remoteId, NOW, UUID.randomUUID()), RemoteConnectionState.LINKED);
    }

    private static Money money() { return new Money(new BigDecimal("100.00"), Currency.EUR); }

    private static GygReservation hold(ChannelEnvironment environment, UUID id, String reference,
                                        String remote, ReservationState state, Instant expiry) {
        var option = option("held-option", 999, false);
        var snapshot = new OptionSnapshot(UUID.randomUUID(), option.id(), option.supplierProductId(), 1,
                option.mapping(), option.configuration());
        var departure = new Departure(DATE, LocalTime.of(2, 0), ZONE, ZoneOffset.ofHours(3));
        var selected = new SelectedDeparture(departure, new SourceDepartureReference(SOURCE, departure),
                new InventoryBucketReference.DepartureBucket(new InventoryDayId(environment, POOL, DATE), departure.startTime()));
        var party = new ParticipantConfiguration(List.of(new ParticipantLine(TicketCategory.ADULT, 1, null)));
        var quote = new RetailQuote(Currency.EUR,
                List.of(new PricedParticipantLine(TicketCategory.ADULT, 1, null, money(), money())), money(), NOW);
        return GygReservation.restore(new GygReservation.State(id, environment, new SupplierReservationReference(reference),
                new GygReferences(remote, "activity"), snapshot, selected, party, quote, UUID.randomUUID(),
                NOW.minusSeconds(3600), expiry, state), -1);
    }

    private static GygBooking booking(GygReservation hold, String reference) {
        var s = hold.snapshot();
        return GygBooking.restore(new GygBooking.State(UUID.randomUUID(), s.environment(),
                new SupplierBookingReference(reference), s.id(), s.reference(), s.gygReferences(),
                s.option(), s.departure(), s.participants(), s.quote(), s.inventoryClaimId(),
                List.of(new Traveler("Test", "Traveler", "test@example.test", "+000")),
                new PickupDetails("Test Hotel", "Pickup address", "Lobby"),
                List.of(new Ticket(TicketCategory.ADULT, "stable-" + reference, TicketCodeType.QR_CODE, NOW)),
                BookingState.CONFIRMED, NOW, null, null), -1);
    }
}
