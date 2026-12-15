package com.example.demo.iam.internal.application;

import com.example.demo.iam.SessionRevocation;
import com.example.demo.iam.internal.domain.user.UserRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.hibernate.query.NativeQuery;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads the users table and retained account lifecycle markers through one shared read-through cache.
 *
 * <p>The cache exists because {@link #state} runs on EVERY authenticated request — it is the
 * price of revocation at all. Thirty seconds is the honesty window: a cut performed elsewhere (an admin
 * suspending an account through the state use case, another instance) bites within that, while a cut
 * performed THROUGH this service bites immediately on this instance, because it drops its own entry.
 * Permanent removals have the same thirty-second propagation bound. Stale entries refresh on read;
 * no scheduled work or additional cache is needed.
 */
@Service
class SessionRevocationService implements SessionRevocation {

    private static final Duration CACHE_TTL = Duration.ofSeconds(30);

    private final UserRepository users;
    private final EntityManager entities;
    private final Clock clock;
    private final ConcurrentHashMap<UUID, CachedState> cache = new ConcurrentHashMap<>();

    SessionRevocationService(UserRepository users, EntityManager entities, Clock clock) {
        this.users = users;
        this.entities = entities;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void endAllSessions(UUID userId) {
        users.findById(userId).ifPresent(user -> {
            user.endAllSessions(clock.instant());
            users.save(user);
        });
        cache.remove(userId);
    }

    @Override
    public Optional<Instant> sessionsNotBefore(UUID userId) {
        return Optional.ofNullable(state(userId).sessionsNotBefore());
    }

    @Override
    public State state(UUID userId) {
        if (userId == null) {
            return new State(null, false);
        }
        Instant now = clock.instant();
        CachedState cached = cache.get(userId);
        if (cached != null && cached.freshAt(now)) {
            return cached.state();
        }
        State state = readState(userId);
        cache.put(userId, new CachedState(state, now.plus(CACHE_TTL)));
        return state;
    }

    @SuppressWarnings("unchecked")
    private State readState(UUID userId) {
        // A JPA native query also flushes pending account changes in an existing transaction.
        // Starting from lifecycle keeps the removal marker readable after the users row is gone.
        List<Object[]> rows = entities.createNativeQuery("""
                select u.sessions_not_before as cut,
                       g.removed_at is not null as permanently_removed
                from iam_account_lifecycle g
                left join users u on u.id = g.account_id
                where g.account_id = :id
                """).unwrap(NativeQuery.class)
                .addScalar("cut", Instant.class)
                .addScalar("permanently_removed", Boolean.class)
                .setParameter("id", userId)
                .getResultList();
        if (rows.isEmpty()) {
            return new State(null, false);
        }
        Object[] row = rows.getFirst();
        return new State((Instant) row[0], (Boolean) row[1]);
    }

    private record CachedState(State state, Instant staleAt) {
        boolean freshAt(Instant now) {
            return now.isBefore(staleAt);
        }
    }
}
