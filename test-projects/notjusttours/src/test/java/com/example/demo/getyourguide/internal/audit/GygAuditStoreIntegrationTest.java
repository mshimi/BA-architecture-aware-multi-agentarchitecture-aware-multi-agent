package com.example.demo.getyourguide.internal.audit;

import java.util.List;
import org.junit.jupiter.api.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.testcontainers.containers.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class GygAuditStoreIntegrationTest {
    static final PostgreSQLContainer<?> DB = new PostgreSQLContainer<>("postgres:17-alpine");
    static JdbcTemplate jdbc;
    static DriverManagerDataSource ds;
    static GygAuditStore store;

    @BeforeAll static void database() {
        DB.start();
        ds = new DriverManagerDataSource(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword());
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V48__gyg_request_audit.sql"),
                new ClassPathResource("db/migration/V49__gyg_audit_manual_cleanup.sql")).execute(ds);
        jdbc = new JdbcTemplate(ds);
        store = new GygAuditStore(jdbc, new DataSourceTransactionManager(ds));
    }
    @AfterAll static void stop() { DB.stop(); }
    @BeforeEach void clean() {
        jdbc.update("delete from gyg_request_audit");
        jdbc.update("delete from gyg_audit_deleted_events");
        jdbc.update("delete from gyg_audit_cleanup_operations");
    }

    @Test void storesJsonAndSearchReferencesAndDeduplicatesAfterAckFailure() {
        var event = GygAuditDeliveryTest.event();
        store.save(List.of(event));
        // Simulate a committed push whose HTTP acknowledgement was lost.
        store.save(List.of(event));
        assertThat(jdbc.queryForObject("select count(*) from gyg_request_audit", Integer.class)).isEqualTo(1);
        var row = jdbc.queryForMap("select * from gyg_request_audit where id=?", event.id());
        assertThat(row).containsEntry("product_id", "gyg-123").containsEntry("booking_reference", "NJT-B-1")
                .containsEntry("gyg_booking_reference", "GYG-B-1").containsEntry("reservation_reference", "NJT-R-1")
                .containsEntry("environment", "PRODUCTION");
        assertThat(row.get("recorded_at")).isNotNull();
        var reloaded = JsonMapper.builder().build().readValue(row.get("event").toString(), GygRequestAuditEvent.class);
        assertThat(reloaded).isEqualTo(event);
    }

    @Test void failingBatchRollsBackEveryRow() {
        var good = GygAuditDeliveryTest.event();
        var bad = new GygRequestAuditEvent(1, java.util.UUID.randomUUID(), good.occurredAt(), good.environment(),
                "X".repeat(33), good.endpoint(), good.query(), good.pathVariables(), 200, null, 0, false, good.request(), good.response());
        assertThatThrownBy(() -> store.save(List.of(good, bad))).isInstanceOf(org.springframework.dao.DataAccessException.class);
        assertThat(jdbc.queryForObject("select count(*) from gyg_request_audit", Integer.class)).isZero();
    }

    @Test void storeCommitsIndependentlyOfThePushCallersTransaction() {
        var outer = new org.springframework.transaction.support.TransactionTemplate(new DataSourceTransactionManager(ds));
        outer.executeWithoutResult(status -> { store.save(List.of(GygAuditDeliveryTest.event())); status.setRollbackOnly(); });
        assertThat(jdbc.queryForObject("select count(*) from gyg_request_audit", Integer.class)).isEqualTo(1);
    }

    GygAuditCleanup cleanup() { return new GygAuditCleanup(jdbc, new DataSourceTransactionManager(ds)); }
    GygAuditCleanup.Range range() {
        return new GygAuditCleanup.Range(com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment.PRODUCTION,
                java.time.LocalDate.of(2026,9,21), java.time.LocalDate.of(2026,9,21));
    }
    GygRequestAuditEvent at(String time, com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment environment) {
        var e = GygAuditDeliveryTest.event();
        return new GygRequestAuditEvent(1,e.id(),java.time.Instant.parse(time),environment,e.method(),e.endpoint(),e.query(),e.pathVariables(),
                e.httpStatus(),e.errorCode(),e.durationNanos(),e.unhandledFailure(),e.request(),e.response());
    }
    @Test void manualDeletionHonorsInclusiveUtcDaysAndEnvironmentAndCannotBeResurrected() {
        var prod = com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment.PRODUCTION;
        var removed = at("2026-09-21T00:00:00Z",prod);
        var last = at("2026-09-21T23:59:59.999999Z",prod);
        store.save(List.of(removed,last,at("2026-09-20T23:59:59.999999Z",prod),at("2026-09-22T00:00:00Z",prod),
                at("2026-09-21T12:00:00Z",com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment.SANDBOX)));
        var service = cleanup();
        assertThat(service.preview(range()).count()).isEqualTo(2);
        var actor = java.util.UUID.randomUUID();
        assertThat(service.clear(range(),2,actor).deletedCount()).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from gyg_request_audit",Integer.class)).isEqualTo(3);
        assertThat(jdbc.queryForObject("select count(*) from gyg_audit_deleted_events",Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select actor_id from gyg_audit_cleanup_operations",java.util.UUID.class)).isEqualTo(actor);
        store.save(List.of(removed,last));
        assertThat(service.preview(range()).count()).isZero();
        assertThat(jdbc.queryForObject("select count(*) from gyg_request_audit",Integer.class)).isEqualTo(3);
    }
    @Test void stalePreviewCannotDeleteAnExpandedRange() {
        var service = cleanup();
        long before = service.preview(range()).count();
        store.save(List.of(GygAuditDeliveryTest.event()));
        assertThatThrownBy(() -> service.clear(range(),before,java.util.UUID.randomUUID())).isInstanceOf(GygAuditCleanup.Changed.class);
        assertThat(service.preview(range()).count()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from gyg_audit_cleanup_operations",Integer.class)).isZero();
    }
    @Test void failedCleanupRollsBackDeletionReceiptsAndRowsTogether() {
        var event = GygAuditDeliveryTest.event(); store.save(List.of(event));
        var tx = new org.springframework.transaction.support.TransactionTemplate(new DataSourceTransactionManager(ds));
        tx.executeWithoutResult(status -> { cleanup().clear(range(),1,java.util.UUID.randomUUID()); status.setRollbackOnly(); });
        assertThat(cleanup().preview(range()).count()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from gyg_audit_deleted_events",Integer.class)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from gyg_audit_cleanup_operations",Integer.class)).isZero();
    }
}
