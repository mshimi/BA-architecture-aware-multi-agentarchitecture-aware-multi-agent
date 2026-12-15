package com.example.demo.markup.internal.infrastructure;

import com.example.demo.markup.MarkupEvent;
import com.example.demo.markup.MarkupException;
import com.example.demo.markup.MarkupProvider;
import com.example.demo.markup.MarkupScope;
import com.example.demo.markup.internal.domain.Markup;
import com.example.demo.markup.internal.domain.MarkupRepository;
import com.example.demo.supplier.ServiceType;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * {@link MarkupProvider} implementation: resolves each request via the scope specificity ladder over an
 * in-memory index of the active markup set, rebuilt from the repository on a short TTL. Admin writes publish
 * {@link MarkupEvent.Changed}, which {@link #onMarkupChanged} turns into an immediate cache invalidation, so
 * the TTL only bounds staleness across instances / missed events.
 *
 * <p>Rules carry an optional validity window; the index holds every active row per scope key and resolution
 * picks the one whose window contains <em>now</em> (the DB exclusion constraint guarantees at most one, but
 * the pick is defensive: newest first). A rung whose rows are all outside their window falls through to the
 * next rung, so a pre-staged seasonal rule stays dormant until its window opens. The cache TTL also bounds
 * how long a window transition takes to be observed (≤ 60s after the eviction-free path).
 *
 * <p>The synthetic fallback percentage comes from {@link MarkupProperties} ({@code app.markup.default-percentage},
 * default {@link MarkupProvider#DEFAULT_PERCENTAGE}).
 *
 * <p>Mirrors the currency conversion resolver: a hot, allocation-light read path off a cached snapshot.
 */
@Component
@EnableConfigurationProperties(MarkupProperties.class)
class MarkupResolver implements MarkupProvider {

    private static final Duration CACHE_TTL = Duration.ofSeconds(60);

    private final MarkupRepository repository;
    private final MarkupProperties properties;

    private final Object lock = new Object();
    private volatile Snapshot snapshot;

    MarkupResolver(MarkupRepository repository, MarkupProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    @Override
    public List<MarkupResult> resolve(List<MarkupRequest> requests) {
        for (MarkupRequest req : requests) {
            if (req.supplierId() == null) {
                throw new MarkupException.MissingSupplierId();
            }
        }
        Map<String, List<Markup>> index = index();
        Instant now = Instant.now();
        return requests.stream().map(req -> resolveOne(req, index, now, properties.defaultPercentage())).toList();
    }

    /** Drop the cached snapshot so the next resolve reloads. Fired after a markup write commits. */
    @ApplicationModuleListener
    void onMarkupChanged(MarkupEvent event) {
        synchronized (lock) {
            this.snapshot = null;
        }
    }

    private Map<String, List<Markup>> index() {
        Snapshot current = this.snapshot;
        if (current != null && Instant.now().isBefore(current.expiresAt())) {
            return current.index();
        }
        synchronized (lock) {
            current = this.snapshot;
            if (current != null && Instant.now().isBefore(current.expiresAt())) {
                return current.index();
            }
            Map<String, List<Markup>> rebuilt = buildIndex(repository.findAllActive());
            this.snapshot = new Snapshot(rebuilt, Instant.now().plus(CACHE_TTL));
            return rebuilt;
        }
    }

    /** Scope key → active rows, newest first (windows may make several rows share a key). */
    private static Map<String, List<Markup>> buildIndex(List<Markup> active) {
        Map<String, List<Markup>> index = new HashMap<>(active.size() * 2);
        for (Markup m : active) {
            index.computeIfAbsent(key(name(m.serviceType()), id(m.serviceId()), id(m.supplierId())),
                    k -> new java.util.ArrayList<>(2)).add(m);
        }
        Comparator<Markup> newestFirst = Comparator.comparing(Markup::createdAt).reversed();
        index.values().forEach(rows -> rows.sort(newestFirst));
        return index;
    }

    /**
     * Walk the ladder most-specific first; the first stored match <em>valid now</em> wins, else the synthetic
     * default. The type-carrying probes are gated on a non-null {@code serviceType}: with a null type, the
     * TYPE_SUPPLIER key would equal the SUPPLIER key (and TYPE equal GLOBAL), mislabeling the resolved scope in
     * the result (F3) — a typeless request legitimately resolves only the supplier / global rungs.
     */
    private static MarkupResult resolveOne(MarkupRequest req, Map<String, List<Markup>> index, Instant now,
                                           java.math.BigDecimal defaultPercentage) {
        String type = name(req.serviceType());
        String service = id(req.serviceId());
        String supplier = id(req.supplierId());
        boolean hasType = req.serviceType() != null;
        boolean hasService = req.serviceId() != null;

        Probe[] probes = {
                new Probe(MarkupScope.EXACT, key(type, service, supplier), hasType && hasService),
                new Probe(MarkupScope.TYPE_SERVICE, key(type, service, ""), hasType && hasService),
                new Probe(MarkupScope.TYPE_SUPPLIER, key(type, "", supplier), hasType),
                new Probe(MarkupScope.SUPPLIER, key("", "", supplier), true),
                new Probe(MarkupScope.TYPE, key(type, "", ""), hasType),
                new Probe(MarkupScope.GLOBAL, key("", "", ""), true),
        };
        for (Probe p : probes) {
            if (!p.applicable()) {
                continue;
            }
            List<Markup> rows = index.get(p.key());
            if (rows == null) {
                continue;
            }
            for (Markup m : rows) {
                if (m.appliesAt(now)) {
                    return new MarkupResult(m.percentage(), p.scope(), m.id());
                }
            }
        }
        return new MarkupResult(defaultPercentage, MarkupScope.DEFAULT, DEFAULT_MARKUP_ID);
    }

    private static String key(String type, String service, String supplier) {
        return type + "|" + service + "|" + supplier;
    }

    private static String name(ServiceType type) {
        return type == null ? "" : type.name();
    }

    private static String id(UUID id) {
        return id == null ? "" : id.toString();
    }

    private record Probe(MarkupScope scope, String key, boolean applicable) {}

    private record Snapshot(Map<String, List<Markup>> index, Instant expiresAt) {}
}
