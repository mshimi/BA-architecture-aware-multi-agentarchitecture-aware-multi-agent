package com.example.demo.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class RegistrationSecurityPermissionsMigrationTest {

    @Autowired JdbcTemplate jdbc;
    @Autowired DataSource dataSource;

    @Test
    void grantsActiveAdminsOnceAndPreservesOtherPermissionsAndRevocations() {
        UUID active = seed("ACTIVE", "[\"VIEW_AUDIT_LOG\"]");
        UUID partial = seed("ACTIVE", "[\"VIEW_REGISTRATION_SECURITY\"]");
        UUID complete = seed("ACTIVE",
                "[\"VIEW_REGISTRATION_SECURITY\",\"MANAGE_REGISTRATION_SECURITY\"]");
        UUID revoked = seed("REVOKED", "[\"MANAGE_ADMINS\"]");
        var migration = new ResourceDatabasePopulator(new ClassPathResource(
                "db/migration/V37__registration_security_permissions.sql"));
        migration.execute(dataSource);
        migration.execute(dataSource);

        for (UUID id : new UUID[] {active, partial}) {
            var row = jdbc.queryForMap("select * from admins where user_id = ?", id);
            assertThat(row.get("permissions").toString())
                    .contains("VIEW_REGISTRATION_SECURITY", "MANAGE_REGISTRATION_SECURITY");
            assertThat(row.get("version")).isEqualTo(8L);
            assertThat(row.get("updated_by")).isNull();
            assertThat(jdbc.queryForObject("select count(*) from audit_entries where dedupe_key = ?",
                    Long.class, "migration:V37:registration-security:" + id)).isEqualTo(1L);
        }
        assertThat(jdbc.queryForObject("select permissions::text from admins where user_id = ?",
                String.class, active)).contains("VIEW_AUDIT_LOG");
        assertThat(jdbc.queryForObject("select jsonb_array_length(permissions) from admins where user_id = ?",
                Integer.class, partial)).isEqualTo(2);
        for (UUID id : new UUID[] {complete, revoked}) {
            assertThat(jdbc.queryForObject("select version from admins where user_id = ?",
                    Long.class, id)).isEqualTo(7L);
            assertThat(jdbc.queryForObject("select count(*) from audit_entries where dedupe_key = ?",
                    Long.class, "migration:V37:registration-security:" + id)).isZero();
        }
        assertThat(jdbc.queryForObject("select permissions::text from admins where user_id = ?",
                String.class, revoked)).doesNotContain("REGISTRATION_SECURITY");
    }

    private UUID seed(String status, String permissions) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into admins
                    (user_id, created_at, updated_at, updated_by, status, permissions, version)
                values (?, '2026-01-01T00:00:00Z', '2026-01-01T00:00:00Z', ?, ?, ?::jsonb, 7)
                """, id, UUID.randomUUID(), status, permissions);
        return id;
    }
}
