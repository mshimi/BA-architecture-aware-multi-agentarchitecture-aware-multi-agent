package com.example.demo.excursionref.internal.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.excursionref.ExcursionRefQueries;
import com.example.demo.excursionref.TagView;
import com.example.demo.language.Language;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * The 2026-08 tag-name migration against real Postgres: a legacy plain-English row (what production holds) must
 * come back through the converter as a {@code Translated} after the runner, an already-migrated row must survive a
 * re-run untouched (the runner executes on every start), and the English text must be preserved verbatim —
 * including characters JSON needs escaped.
 */
@SpringBootTest
@Transactional
class TagNameI18nMigrationIntegrationTest {

    @Autowired
    TagNameI18nMigration migration;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ExcursionRefQueries queries;

    @Autowired
    CacheManager cacheManager;

    @Test
    void legacyPlainNamesAreWrappedOnceAndSurviveReRuns() throws Exception {
        UUID legacy = UUID.randomUUID();
        UUID quoted = UUID.randomUUID();
        jdbc.update("insert into excursion_tags (id, name, slug, active) values (?, ?, ?, true)",
                legacy, "Family Friendly", "mig-family-friendly");
        // JSON-hostile characters must survive the wrap verbatim.
        jdbc.update("insert into excursion_tags (id, name, slug, active) values (?, ?, ?, true)",
                quoted, "Kids \"VIP\" & Co", "mig-kids-vip");

        migration.run(null);
        migration.run(null); // idempotent: the second pass must not double-wrap

        // The read side caches the full tag list; drop it so the reads below see this test's rows.
        cacheManager.getCacheNames().forEach(name -> Objects.requireNonNull(cacheManager.getCache(name)).clear());
        TagView.Detail family = queries.tag(legacy).orElseThrow();
        assertThat(family.name(Language.ENGLISH)).isEqualTo("Family Friendly");
        assertThat(family.name().raw()).containsOnlyKeys(Language.ENGLISH);
        assertThat(queries.tag(quoted).orElseThrow().name(Language.ENGLISH)).isEqualTo("Kids \"VIP\" & Co");
    }
}
