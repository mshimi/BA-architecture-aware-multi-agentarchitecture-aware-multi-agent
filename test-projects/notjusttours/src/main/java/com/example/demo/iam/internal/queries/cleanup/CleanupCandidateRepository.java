package com.example.demo.iam.internal.queries.cleanup;

import com.example.demo.iam.internal.domain.cleanup.CleanupWindow;
import com.example.demo.shared.Page;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Identity/time matches only. Business-reference checks still decide eligibility. */
@Repository
@Transactional(readOnly = true, timeout = 5)
public class CleanupCandidateRepository {

    private static final String FROM = """
            from users u
            join customer_profiles p on p.user_id = u.id
            where u.role = 'CUSTOMER'
              and u.signup_source = 'EMAIL'
              and u.state = 'PENDING_VERIFICATION'
              and u.supplier_id is null
              and p.created_at >= :createdFrom
              and p.created_at <= :createdThrough
              and not exists (
                  select 1 from user_credentials c
                  where c.user_id = u.id and c.signup_source <> 'EMAIL'
              )
            """;

    private static final String SELECT = """
            select u.id, u.email,
                   trim(concat_ws(' ', u.first_name, u.last_name)) as display_name,
                   p.created_at
            """;

    private static final RowMapper<Candidate> ROW = (rs, index) -> new Candidate(
            rs.getObject("id", UUID.class), rs.getString("email"),
            rs.getString("display_name"), rs.getTimestamp("created_at").toInstant());

    private final NamedParameterJdbcTemplate jdbc;

    public CleanupCandidateRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Page<Candidate> search(CleanupWindow window, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Use a non-negative page and size 1–100.");
        }
        var parameters = parameters(window)
                .addValue("limit", size)
                .addValue("offset", (long) page * size);
        Long total = jdbc.queryForObject("select count(*) " + FROM, parameters, Long.class);
        List<Candidate> items = jdbc.query(SELECT + FROM
                + " order by p.created_at desc, u.id limit :limit offset :offset",
                parameters, ROW);
        return new Page<>(items, page, size, total == null ? 0 : total);
    }

    /** Bounded keyset traversal for preparing selections across every result page. */
    public List<Candidate> scan(CleanupWindow window, UUID afterId, int size) {
        if (size < 1 || size > 1000) {
            throw new IllegalArgumentException("Scan size must be between 1 and 1000.");
        }
        var parameters = parameters(window).addValue("limit", size);
        String cursor = "";
        if (afterId != null) {
            cursor = " and u.id > :afterId";
            parameters.addValue("afterId", afterId);
        }
        return jdbc.query(SELECT + FROM + cursor
                + " order by u.id limit :limit", parameters, ROW);
    }

    public List<Candidate> matching(CleanupWindow window, Set<UUID> accountIds) {
        Set<UUID> ids = Set.copyOf(accountIds);
        if (ids.size() > 1000) {
            throw new IllegalArgumentException("Select at most 1000 explicit account IDs.");
        }
        if (ids.isEmpty()) return List.of();
        return jdbc.query(SELECT + FROM + " and u.id in (:ids) order by u.id",
                parameters(window).addValue("ids", ids), ROW);
    }

    private static MapSqlParameterSource parameters(CleanupWindow window) {
        return new MapSqlParameterSource()
                .addValue("createdFrom",
                        OffsetDateTime.ofInstant(window.createdFrom(), ZoneOffset.UTC))
                .addValue("createdThrough",
                        OffsetDateTime.ofInstant(window.createdThrough(), ZoneOffset.UTC));
    }

    public record Candidate(UUID id, String email, String displayName, Instant createdAt) {}
}
