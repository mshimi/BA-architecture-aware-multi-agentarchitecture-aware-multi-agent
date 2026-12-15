package com.example.demo.getyourguide.internal.infrastructure.persistence;

import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.getyourguide.internal.domain.shared.GygRepositoryConflictException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.SQLErrorCodeSQLExceptionTranslator;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * JDBC mechanics shared by the four aggregate adapters. SQL identifiers come only from
 * adapter constants; all caller values are bound parameters. Uses Spring's transaction-bound
 * connection, including when the application's JpaTransactionManager owns the transaction.
 */
@Component
class JdbcAggregateStore {
    final NamedParameterJdbcTemplate jdbc;
    private final GygSnapshotCodec codec = new GygSnapshotCodec();

    JdbcAggregateStore(DataSource dataSource) {
        jdbc = new NamedParameterJdbcTemplate(dataSource);
        jdbc.getJdbcTemplate().setExceptionTranslator(new SQLErrorCodeSQLExceptionTranslator(dataSource));
    }

    static String key(ChannelEnvironment environment, UUID id) {
        return Objects.requireNonNull(environment).name() + ":" + Objects.requireNonNull(id);
    }

    static void requireTransaction() {
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            throw new IllegalStateException("Aggregate writes and locks require a caller-owned read-write transaction");
        }
    }

    static int limit(int limit) {
        if (limit < 1 || limit > 1000) throw new IllegalArgumentException("Limit must be between 1 and 1000");
        return limit;
    }

    long save(String table, String key, long expectedVersion, Object state, Map<String, Object> metadata) {
        requireTransaction();
        if (expectedVersion < -1 || expectedVersion == Long.MAX_VALUE) {
            throw new IllegalArgumentException("Invalid persistence version");
        }
        Map<String, Object> values = new LinkedHashMap<>(metadata);
        values.put("storage_key", key);
        values.put("snapshot", codec.write(state));
        values.put("version", expectedVersion + 1);
        values.put("schema_version", 1);
        try {
            if (expectedVersion == -1) {
                String columns = String.join(", ", values.keySet());
                String bindings = values.keySet().stream()
                        .map(column -> column.equals("snapshot") ? "cast(:snapshot as jsonb)" : ":" + column)
                        .collect(Collectors.joining(", "));
                jdbc.update("insert into " + table + " (" + columns + ") values (" + bindings + ")", parameters(values));
            } else {
                String assignments = values.keySet().stream().filter(column -> !column.equals("storage_key"))
                        .map(column -> column + " = " + (column.equals("snapshot") ? "cast(:snapshot as jsonb)" : ":" + column))
                        .collect(Collectors.joining(", "));
                values.put("expected_version", expectedVersion);
                int changed = jdbc.update("update " + table + " set " + assignments
                        + " where storage_key = :storage_key and version = :expected_version", parameters(values));
                if (changed != 1) throw new GygRepositoryConflictException("Stale or missing aggregate: " + key);
            }
            return expectedVersion + 1;
        } catch (DuplicateKeyException conflict) {
            throw new GygRepositoryConflictException("Duplicate aggregate/reference identity: " + key, conflict);
        }
    }

    <S, T> List<T> read(String table, String predicate, Map<String, ?> parameters,
                       Class<S> stateType, BiFunction<S, Long, T> restore, String suffix) {
        return jdbc.query("select snapshot, version, schema_version from " + table + " where " + predicate + suffix,
                parameters(parameters), (rs, row) -> {
                    if (rs.getInt("schema_version") != 1) throw new IllegalStateException("Unsupported GYG snapshot schema");
                    return restore.apply(codec.read(rs.getString("snapshot"), stateType), rs.getLong("version"));
                });
    }

    private static Map<String, Object> parameters(Map<String, ?> input) {
        Map<String, Object> result = new HashMap<>();
        input.forEach((key, value) -> result.put(key, value instanceof Instant time ? Timestamp.from(time) : value));
        return result;
    }
}

