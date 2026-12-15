package com.example.demo.shared.infrastructure;

import tools.jackson.databind.json.JsonMapper;

/**
 * The single Jackson 3 {@link JsonMapper} instance shared by every path that (de)serializes our JSON value
 * objects, so the stored shape can never drift between writers and readers:
 *
 * <ul>
 *   <li>the <strong>write</strong> side — Hibernate's {@link JacksonJsonFormatMapper} for
 *       {@code @JdbcTypeCode(SqlTypes.JSON)} columns (registered by {@link HibernateJsonConfig});</li>
 *   <li>the <strong>read</strong> side — the jOOQ {@code Converter}s for the same {@code jsonb} columns.</li>
 * </ul>
 *
 * <p>A static holder rather than a Spring {@code @Bean}: Spring Boot already publishes its own autoconfigured
 * {@link JsonMapper} bean, and jOOQ instantiates its converters by reflection (outside the Spring context), so
 * neither can be handed a bean. A single {@code static final} instance is the one place both can reach.
 */
public final class SharedJsonMapper {

    /** The shared mapper — plain Jackson 3 defaults, honoring the {@code @JsonValue}/{@code @JsonCreator} on our VOs. */
    public static final JsonMapper INSTANCE = JsonMapper.builder().build();

    private SharedJsonMapper() {
    }
}
