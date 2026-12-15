package com.example.demo.getyourguide.internal.infrastructure.persistence;
import com.example.demo.getyourguide.internal.domain.configuration.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.testcontainers.containers.PostgreSQLContainer;
import static org.assertj.core.api.Assertions.*;

class GygConfigurationIntegrationTest {
    static final PostgreSQLContainer<?> DB=new PostgreSQLContainer<>("postgres:17-alpine");
    static JdbcTemplate jdbc;
    @BeforeAll static void database() {
        DB.start();var ds=new DriverManagerDataSource(DB.getJdbcUrl(),DB.getUsername(),DB.getPassword());
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V29__gyg_configuration.sql")).execute(ds);jdbc=new JdbcTemplate(ds);
    }
    @AfterAll static void stop() { DB.stop(); }
    @Test void persistsAndIsolatesEnvironmentsWithAuditedOptimisticUpdates() {
        var repo=new JdbcGygConfigurationRepository(jdbc);var env=ChannelEnvironment.SANDBOX;
        assertThat(repo.find(env)).isEmpty();
        var original=new GygConfiguration(env,0,new BigDecimal("20"),24,UUID.randomUUID(),Instant.parse("2026-09-13T08:00:00Z"));
        repo.save(original,-1);
        assertThat(new JdbcGygConfigurationRepository(jdbc).find(env).orElseThrow().commissionPercentage()).isEqualByComparingTo("20");
        assertThat(repo.find(ChannelEnvironment.PRODUCTION)).isEmpty();
        assertThatThrownBy(()->repo.save(original,-1)).isInstanceOf(GygRepositoryConflictException.class);
        var updated=new GygConfiguration(env,1,new BigDecimal("25"),48,UUID.randomUUID(),original.updatedAt().plusSeconds(1));
        repo.save(updated,0);
        assertThatThrownBy(()->repo.save(updated,0)).isInstanceOf(GygRepositoryConflictException.class);
        assertThat(repo.find(env).orElseThrow().updatedBy()).isEqualTo(updated.updatedBy());
        assertThat(repo.find(env).orElseThrow().minimumLeadHours()).isEqualTo(48);
        assertThat(repo.find(ChannelEnvironment.CERTIFICATION)).isEmpty();
    }
}
