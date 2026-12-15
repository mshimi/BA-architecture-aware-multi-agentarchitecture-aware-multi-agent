package com.example.demo.catalog.internal.domain.excursion.media;

import java.io.Serializable;
import java.util.UUID;

/**
 * A single media reference with a display priority, so an excursion's images / videos can be ordered. Items
 * are sorted by ascending {@code priority} (lower shown first). {@code mediaId} is a loose {@link UUID}
 * reference to the {@code media} module. A pure value — no behaviour.
 *
 * <p>Persisted only as a JSON element (Media.images / videos) — a plain record, not {@code @Embeddable}: an
 * embeddable in a {@code @JdbcTypeCode(JSON)} column routes Hibernate through its structured-JSON serializer
 * instead of the Jackson {@code FormatMapper}, which mis-maps our value objects.
 */
public record MediaItem(UUID mediaId, int priority) implements Serializable {
}