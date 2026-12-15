package com.example.demo.getyourguide.internal.infrastructure.persistence;

import java.nio.file.Path;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.testcontainers.containers.PostgreSQLContainer;
import static org.assertj.core.api.Assertions.*;

/** Reproduces an older local schema whose GYG tables exist but Flyway's history ends at V23. */
class GygLegacySchemaRecoveryIntegrationTest {
    @Test
    void preservesLegacyRowsAndLetsTheUnchangedV24ThroughV27ChainRun() {
        try (var db = new PostgreSQLContainer<>("postgres:17-alpine")) {
            db.start();
            var ds = new DriverManagerDataSource(db.getJdbcUrl(), db.getUsername(), db.getPassword());
            var jdbc = new JdbcTemplate(ds);
            new ResourceDatabasePopulator(new FileSystemResource(
                    "src/main/resources/db/migration/V24__getyourguide.sql")).execute(ds);
            jdbc.update("""
                    insert into gyg_availability_pushes(push_key,attempts,product_id,slot_instant,slot_text,state,version)
                    values ('legacy-marker',0,'old-product',current_timestamp,'old-slot','IDLE',0)
                    """);
            var recovery = new ResourceDatabasePopulator(new FileSystemResource(
                    "src/main/resources/db/maintenance/archive_legacy_gyg_before_v24.sql"));
            recovery.setSeparator(ScriptUtils.EOF_STATEMENT_SEPARATOR);
            assertThatThrownBy(() -> recovery.execute(ds)).hasStackTraceContaining("Expected public.flyway_schema_history_v2; no changes made");
            assertThat(jdbc.queryForObject("select count(*) from gyg_availability_pushes", Integer.class)).isEqualTo(1);

            // The unversioned legacy tables coexist with the full application schema through V23.
            // Baseline at zero so V1..V23 actually create that schema instead of pretending it exists.
            var beforeRecovery = Flyway.configure().dataSource(ds).table("flyway_schema_history_v2")
                    .defaultSchema("public").schemas("public").baselineVersion("0").target("23")
                    .locations("filesystem:" + Path.of("src/main/resources/db/migration").toAbsolutePath()).load();
            beforeRecovery.baseline();
            assertThat(beforeRecovery.migrate().migrationsExecuted).isEqualTo(23);
            var historyBeforeRecovery = jdbc.queryForList("select * from flyway_schema_history_v2 order by installed_rank");
            recovery.execute(ds);
            recovery.execute(ds); // A repeated recovery before restart is harmless.
            assertThat(jdbc.queryForObject("select count(*) from gyg_legacy_before_v24.gyg_availability_pushes", Integer.class)).isEqualTo(1);
            assertThat(jdbc.queryForList("select * from flyway_schema_history_v2 order by installed_rank")).isEqualTo(historyBeforeRecovery);
            // Run the entire remaining application migration chain, including non-GYG migrations.
            var flyway = Flyway.configure().configuration(beforeRecovery.getConfiguration()).target("latest").load();
            assertThat(flyway.migrate().migrationsExecuted).isGreaterThanOrEqualTo(4);
            assertThat(flyway.validateWithResult().validationSuccessful).isTrue();
            assertThat(jdbc.queryForObject("select to_regclass('public.gyg_products')::text", String.class)).isNull();
            assertThat(jdbc.queryForObject("select to_regclass('public.gyg_domain_products')::text", String.class)).isNotNull();
            assertThat(jdbc.queryForObject("select to_regclass('public.gyg_admin_product_commands')::text", String.class)).isNotNull();
            assertThat(jdbc.queryForObject("select push_key from gyg_legacy_before_v24.gyg_availability_pushes", String.class))
                    .isEqualTo("legacy-marker");
            assertThatThrownBy(() -> recovery.execute(ds)).hasStackTraceContaining(
                    "Recovery requires successful history through V23 only");
        }
    }
}
