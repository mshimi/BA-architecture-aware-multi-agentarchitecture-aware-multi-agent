package com.example.demo.catalog.internal.queries.views;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * How an excursion's assigned references are ordered on every read — the one rule the storefront detail, the
 * admin editor and the review form share.
 *
 * <p>Two layers, in this precedence:
 * <ol>
 *   <li>the excursion's <strong>own arrangement</strong> ({@code categoryOrder} / {@code infoItemOrder} /
 *       {@code reviewPointOrder} on the row) — the ids it names come first, in that order;</li>
 *   <li>the <strong>global order</strong> the admin arranged on the reference lists ({@code sortOrder} of the
 *       excursionref Summary) — the default when there is no arrangement, and where anything the arrangement does
 *       not name (an id assigned after it was made) lands, i.e. "appended".</li>
 * </ol>
 * The id collections themselves carry no order (they round-trip as hash sets), which is why nothing here ever
 * relies on their iteration order: the default comparator is total (rank → slug → id) so two reads agree.
 *
 * <p>Pure functions over already-resolved items — no I/O, no Spring.
 */
public final class RefOrdering {

    private RefOrdering() {
    }

    /**
     * Arrange {@code items}: those named by {@code customOrder} first, in that order; the rest after them by
     * {@code defaultOrder}. Ids in {@code customOrder} that name no item are ignored (a stale arrangement never
     * hides anything, and never fails a read).
     */
    public static <T> List<T> arrange(Collection<T> items, Function<T, UUID> idOf, List<UUID> customOrder,
            Comparator<T> defaultOrder) {
        Map<UUID, Integer> position = new HashMap<>();
        if (customOrder != null) {
            for (int i = 0; i < customOrder.size(); i++) {
                position.putIfAbsent(customOrder.get(i), i);
            }
        }
        Comparator<T> byArrangement = Comparator.comparingInt(
                item -> position.getOrDefault(idOf.apply(item), Integer.MAX_VALUE));
        List<T> sorted = new ArrayList<>(items);
        sorted.sort(byArrangement.thenComparing(defaultOrder));
        return List.copyOf(sorted);
    }

    /**
     * The global order for a plain named reference: its arranged rank ({@code sortOrder}; an item whose reference
     * no longer resolves ranks last), then the slug (case-insensitive, nulls last), then the id — total, so ties
     * never depend on hash order.
     *
     * @param rankOf the reference's global position, or {@code null} when it does not resolve
     */
    public static <T> Comparator<T> globalOrder(Function<T, UUID> idOf, Function<T, Integer> rankOf,
            Function<T, String> slugOf) {
        Comparator<T> byRank = Comparator.comparingInt(item -> {
            Integer rank = rankOf.apply(item);
            return rank == null ? Integer.MAX_VALUE : rank;
        });
        Comparator<T> bySlug = Comparator.comparing(
                item -> slugOf.apply(item) == null ? null : slugOf.apply(item).toLowerCase(),
                Comparator.nullsLast(Comparator.<String>naturalOrder()));
        return byRank.thenComparing(bySlug).thenComparing(item -> idOf.apply(item).toString());
    }

    /**
     * The default order of an excursion's info block: grouped by kind (an unresolved kind last), the shared
     * references before the excursion's own lines within a kind, then the shared reference's global rank / the
     * custom line's authoring index, then the id.
     *
     * @param kindRank  the kind's display rank ({@code InfoKind.ordinal()}), or {@code null} when unresolved
     * @param isCustom  whether the item is one of the excursion's own lines
     * @param rankOf    the shared reference's global position, or the custom line's authoring index
     */
    public static <T> Comparator<T> infoOrder(Function<T, UUID> idOf, Function<T, Integer> kindRank,
            Predicate<T> isCustom, Function<T, Integer> rankOf) {
        Comparator<T> byKind = Comparator.comparingInt(item -> {
            Integer rank = kindRank.apply(item);
            return rank == null ? Integer.MAX_VALUE : rank;
        });
        Comparator<T> sharedFirst = Comparator.comparingInt(item -> isCustom.test(item) ? 1 : 0);
        Comparator<T> byRank = Comparator.comparingInt(item -> {
            Integer rank = rankOf.apply(item);
            return rank == null ? Integer.MAX_VALUE : rank;
        });
        return byKind.thenComparing(sharedFirst).thenComparing(byRank)
                .thenComparing(item -> idOf.apply(item).toString());
    }
}
