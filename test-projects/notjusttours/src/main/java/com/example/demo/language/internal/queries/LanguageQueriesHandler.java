package com.example.demo.language.internal.queries;

import com.example.demo.language.Language;
import com.example.demo.language.LanguageEvent;
import com.example.demo.language.LanguageQueries;
import com.example.demo.language.LanguageQueryInput;
import com.example.demo.language.LanguageView;
import com.example.demo.shared.annotations.Queries;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.modulith.events.ApplicationModuleListener;

/**
 * Read-side handler implementing {@link LanguageQueries}.
 *
 * <p>Languages are reference data that changes rarely, so the full list is cached in memory and each
 * query just filters the cache — no database hit on the hot path. The cache is loaded lazily from
 * {@link LanguageReadRepository} (a JPQL projection into {@link LanguageView.Detail}) and cleared on
 * any {@link LanguageEvent}, so the next read reloads fresh data.
 */
@Queries
class LanguageQueriesHandler implements LanguageQueries {

    private final LanguageReadRepository repository;

    /**
     * Invalidation counter. Bumped by the event listener; a loaded snapshot is only published to
     * {@link #cache} if no invalidation happened while it was being read. Without this guard a
     * check-then-act race could pin pre-change data indefinitely: thread A misses the cache and
     * starts reading, the admin transaction commits and the listener invalidates, then A stores its
     * stale list — which, with no TTL, would survive until the <em>next</em> language event.
     */
    private final java.util.concurrent.atomic.AtomicLong generation = new java.util.concurrent.atomic.AtomicLong();

    /** Lazily populated snapshot of all languages; {@code null} means "not loaded / invalidated". */
    private volatile Snapshot cache;

    private record Snapshot(long generation, List<LanguageView.Detail> languages) {
    }

    LanguageQueriesHandler(LanguageReadRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<LanguageView> getAllLanguages(LanguageQueryInput input) {
        LanguageQueryInput filter = input != null ? input : LanguageQueryInput.builder().build();
        List<LanguageView> result = new ArrayList<>();
        for (LanguageView.Detail detail : snapshot()) {
            if ((filter.enabledForService() == null || detail.enabledForService() == filter.enabledForService())
                    && (filter.enabledForWeb() == null || detail.enabledForWeb() == filter.enabledForWeb())
                    && (filter.required() == null || detail.required() == filter.required())) {
                result.add(detail);
            }
        }
        return List.copyOf(result);
    }

    /** Returns the cached languages, loading them from the database on first access / after invalidation. */
    private List<LanguageView.Detail> snapshot() {
        long observed = generation.get();
        Snapshot snapshot = cache;
        if (snapshot != null && snapshot.generation() == observed) {
            return snapshot.languages();
        }
        List<LanguageView.Detail> loaded = loadAll();
        // Publish only if nothing invalidated while we were reading; a stale load is still fine to
        // RETURN (it was consistent when read) — it just must not be pinned as the cache.
        if (generation.get() == observed) {
            cache = new Snapshot(observed, loaded);
        }
        return loaded;
    }

    /**
     * Builds the full language set: every {@link Language} enum value, using its persisted view when a
     * row exists, or {@link #defaultFor a default} (disabled, sort order 0) when it does not. So the
     * cache always holds every language.
     */
    private List<LanguageView.Detail> loadAll() {
        Map<Language, LanguageView.Detail> persisted = new EnumMap<>(Language.class);
        for (LanguageView.Detail detail : repository.findAllDetails()) {
            persisted.put(detail.code(), detail);
        }
        List<LanguageView.Detail> all = new ArrayList<>(Language.values().length);
        for (Language code : Language.values()) {
            all.add(persisted.getOrDefault(code, defaultFor(code)));
        }
        all.sort(Comparator.comparingInt(LanguageView.Detail::sortOrder)); // switcher order
        return all;
    }

    /** The view for a language with no persisted state yet: disabled for web and service, not required. */
    private static LanguageView.Detail defaultFor(Language code) {
        return new LanguageView.Detail(code, false, false, false, 0);
    }

    /** Invalidates the cache whenever a language changes; the next query reloads from the database. */
    @ApplicationModuleListener
    void onLanguageChanged(LanguageEvent event) {
        generation.incrementAndGet();
    }
}