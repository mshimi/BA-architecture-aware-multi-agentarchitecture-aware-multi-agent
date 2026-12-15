package com.example.demo.shared.infrastructure;

import org.springframework.boot.jooq.autoconfigure.DefaultConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * jOOQ read-side defaults. {@code fetchSize} makes the Postgres driver stream results in batches instead
 * of buffering a whole result set in memory (the driver only honours it inside a transaction, which the
 * {@code @Transactional(readOnly = true)} readers provide). The admin exports are already bounded by their
 * own 100-row paging, so no {@code maxRows} guard is set here — the statement timeout
 * ({@code statement_timeout=30s} on the datasource) is the runaway backstop.
 */
@Configuration
class JooqReadDefaults {

    @Bean
    DefaultConfigurationCustomizer jooqFetchSize() {
        return configuration -> configuration.settings().withFetchSize(200);
    }
}
