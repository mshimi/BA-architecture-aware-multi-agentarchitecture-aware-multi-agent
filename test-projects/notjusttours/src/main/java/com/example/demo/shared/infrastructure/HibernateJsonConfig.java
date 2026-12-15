package com.example.demo.shared.infrastructure;

import org.hibernate.cfg.AvailableSettings;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the Jackson 3-backed {@link JacksonJsonFormatMapper} as Hibernate's JSON format mapper so that
 * {@code @JdbcTypeCode(SqlTypes.JSON)} columns (e.g. the catalog's excursion content) can be persisted. Uses the
 * shared {@link SharedJsonMapper#INSTANCE} — the same mapper the read-side jOOQ converters use — to avoid
 * bean-init ordering issues during the entity-manager-factory bootstrap and to keep the stored JSON shape
 * identical across the write and read paths.
 */
@Configuration
public class HibernateJsonConfig {

    @Bean
    HibernatePropertiesCustomizer jsonFormatMapperCustomizer() {
        JacksonJsonFormatMapper formatMapper = new JacksonJsonFormatMapper(SharedJsonMapper.INSTANCE);
        return properties -> properties.put(AvailableSettings.JSON_FORMAT_MAPPER, formatMapper);
    }
}
