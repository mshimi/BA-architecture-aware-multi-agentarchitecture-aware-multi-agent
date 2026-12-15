package com.example.demo.excursionref.internal.infrastructure;

import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * One-time, self-healing migration for the 2026-08 change of {@code excursion_tags.name} from a plain English
 * string to {@code TranslatedStringConverter}'s JSON text ({@code {"ENGLISH": "…"}}).
 *
 * <p>The schema is owned by the entities ({@code ddl-auto=update}, no migration framework — a deliberate,
 * documented decision), and {@code ddl-auto=update} neither widens an existing column nor rewrites its rows. So
 * this runner does both, idempotently, on every start:
 *
 * <ul>
 *   <li>widen {@code name} to {@code varchar(4000)} (what the entity now declares; a twelve-language JSON map
 *       does not fit the old 255) — a no-op when already wide enough;</li>
 *   <li>wrap every legacy plain-text name as {@code {"ENGLISH": name}} — the {@code NOT LIKE '{%'} guard makes
 *       re-runs (and fresh databases) match zero rows.</li>
 * </ul>
 *
 * <p>Postgres-only by an explicit product check: every real database here (prod, dev, Testcontainers) is
 * Postgres, and a fresh schema created from the entities needs neither statement. Runs at the highest runner
 * precedence so nothing reads a legacy row through the converter first. Delete this class once every
 * environment has started on it at least once.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class TagNameI18nMigration implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(TagNameI18nMigration.class);

    private final JdbcTemplate jdbc;
    private final DataSource dataSource;

    TagNameI18nMigration(JdbcTemplate jdbc, DataSource dataSource) {
        this.jdbc = jdbc;
        this.dataSource = dataSource;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        try (var connection = dataSource.getConnection()) {
            if (!"PostgreSQL".equalsIgnoreCase(connection.getMetaData().getDatabaseProductName())) {
                return;
            }
        }
        jdbc.execute("alter table excursion_tags alter column name type varchar(4000)");
        int wrapped = jdbc.update(
                "update excursion_tags set name = json_build_object('ENGLISH', name)::text "
                        + "where name is not null and name not like '{%'");
        if (wrapped > 0) {
            log.info("tag-name i18n migration: wrapped {} legacy English-only tag name(s) as JSON", wrapped);
        }
    }
}
