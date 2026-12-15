package com.example.demo.media.internal.infrastructure;

import com.example.demo.media.MediaAccountReferences;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class MediaAccountReferencesAdapter implements MediaAccountReferences {

    private final NamedParameterJdbcTemplate jdbc;

    public MediaAccountReferencesAdapter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true, timeout = 5)
    public Set<UUID> findOwners(Set<UUID> accountIds) {
        Set<UUID> ids = Set.copyOf(accountIds);
        if (ids.isEmpty()) return Set.of();
        var ownerIds = ids.stream().map(UUID::toString).toList();
        return Set.copyOf(jdbc.query("""
                select owner_user_id from media
                where owner_user_id in (:ids)
                union
                select owner_user_id from media_staging
                where owner_user_id in (:ids)
                """, Map.of("ids", ownerIds),
                (rs, row) -> UUID.fromString(rs.getString("owner_user_id"))));
    }
}
