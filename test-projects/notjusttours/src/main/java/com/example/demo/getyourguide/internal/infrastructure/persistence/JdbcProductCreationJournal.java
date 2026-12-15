package com.example.demo.getyourguide.internal.infrastructure.persistence;

import com.example.demo.getyourguide.internal.application.ports.ProductCreationJournal;
import com.example.demo.getyourguide.internal.application.usecases.ProductCreationRejected;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.GygProduct;
import java.nio.charset.StandardCharsets;
import com.example.demo.getyourguide.internal.application.usecases.ProductCreation;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** Database uniqueness serializes concurrent retries; claim, owner and original response commit together. */
@Component
class JdbcProductCreationJournal implements ProductCreationJournal {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final GygSnapshotCodec codec = new GygSnapshotCodec();
    private final JsonMapper fingerprintMapper = JsonMapper.builder()
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .addMixIn(ProductCreation.OptionInput.class, OptionFingerprint.class).build();

    JdbcProductCreationJournal(DataSource dataSource, PlatformTransactionManager transactions) {
        jdbc = new JdbcTemplate(dataSource);
        tx = new TransactionTemplate(transactions);
    }

    @Override
    public GygProduct execute(AdminContext context, Object payload, Supplier<GygProduct> create) {
        String fingerprint = fingerprint(fingerprintMapper.writeValueAsString(payload));
        String key = context.commandKey().orElseThrow();
        return tx.execute(status -> {
            jdbc.update("""
                    insert into gyg_admin_product_commands(environment, actor_id, command_key, fingerprint)
                    values (?, ?, ?, ?) on conflict do nothing
                    """, context.environment().name(), context.actorId(), key, fingerprint);
            var entry = jdbc.queryForObject("""
                    select fingerprint, result_state::text, result_version from gyg_admin_product_commands
                    where environment = ? and actor_id = ? and command_key = ? for update
                    """, (rs, row) -> new Entry(rs.getString(1), rs.getString(2), rs.getLong(3)),
                    context.environment().name(), context.actorId(), key);
            if (!fingerprint.equals(entry.fingerprint()))
                throw new ProductCreationRejected(FailureKind.IDEMPOTENCY_CONFLICT, "commandKey",
                        "This command key was already used with different product input");
            if (entry.json() != null)
                return GygProduct.restore(codec.read(entry.json(), GygProduct.State.class), entry.version());
            GygProduct saved = create.get();
            jdbc.update("""
                    update gyg_admin_product_commands set result_state = cast(? as jsonb), result_version = ?
                    where environment = ? and actor_id = ? and command_key = ?
                    """, codec.write(saved.snapshot()), saved.version(), context.environment().name(), context.actorId(), key);
            return saved;
        });
    }

    private static String fingerprint(String json) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    /** Adding optional grouping must not invalidate retry keys issued for earlier single-area requests. */
    abstract static class OptionFingerprint {
        @JsonInclude(JsonInclude.Include.NON_NULL)
        abstract ProductCreation.PickupGroupInput pickupGroup();
    }

    private record Entry(String fingerprint, String json, long version) {}
}

