package com.example.demo.excursionref.internal.domain.infoitem;

import com.example.demo.excursionref.ExcursionRefEvent;
import com.example.demo.excursionref.InfoType;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.i18n.TranslatedStringConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Aggregate root for an info item — a reusable, translatable phrase of a given {@link InfoType}
 * (inclusion / exclusion / what-to-bring / notice). Identified by a UUID, with a sort order. Every
 * mutation registers a {@link ExcursionRefEvent.InfoItemStateChanged}; content changes (create / text /
 * type) also register a {@link ExcursionRefEvent.InfoItemContentChanged}.
 */
@Entity
@Table(name = "excursion_info_items")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InfoItem extends AbstractAggregateRoot<InfoItem> {

    @Id
    private UUID id;

    @Convert(converter = TranslatedStringConverter.class)
    @Column(nullable = false, length = 4000)
    private Translated<String> text;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InfoType type;

    private boolean active;

    @Column(name = "sort_order")
    private int sortOrder;

    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;

    /** Add a new (inactive) info item of the given type. */
    public static InfoItem create(Translated<String> text, InfoType type, int sortOrder, String createdBy) {
        InfoItem item = new InfoItem();
        item.id = UUID.randomUUID();
        item.text = Objects.requireNonNull(text, "text");
        item.type = Objects.requireNonNull(type, "type");
        item.sortOrder = sortOrder;
        item.active = false;
        item.createdBy = createdBy;
        Instant now = Instant.now();
        item.createdAt = now;
        item.updatedAt = now;
        item.registerEvent(new ExcursionRefEvent.InfoItemStateChanged(item.id));
        item.registerEvent(new ExcursionRefEvent.InfoItemContentChanged(item.id));
        return item;
    }

    public void updateText(Translated<String> text) {
        this.text = Objects.requireNonNull(text, "text");
        contentTouched();
    }

    public void changeType(InfoType type) {
        this.type = Objects.requireNonNull(type, "type");
        contentTouched();
    }

    /** Re-position the item in admin/storefront ordering. No-op when unchanged. */
    public void changeSortOrder(int sortOrder) {
        if (this.sortOrder != sortOrder) {
            this.sortOrder = sortOrder;
            touch();
        }
    }

    /**
     * Bulk re-sequencing: set the position WITHOUT registering a per-aggregate event. The reorder handler calls
     * this for every row of the list and publishes ONE batch {@code InfoItemsReordered} for the whole transaction — a
     * per-item {@code StateChanged} would write N event_publication rows and trigger N no-op reconciliations in
     * catalog. Only a changed value dirties the row; single-item edits keep using {@link #changeSortOrder}.
     */
    public void reposition(int position) {
        if (this.sortOrder != position) {
            this.sortOrder = position;
            this.updatedAt = Instant.now();
        }
    }

    public void activate() {
        if (!active) {
            active = true;
            touch();
        }
    }

    public void deactivate() {
        if (active) {
            active = false;
            touch();
        }
    }

    public UUID id() {
        return id;
    }

    public InfoType type() {
        return type;
    }

    private void touch() {
        this.updatedAt = Instant.now();
        registerEvent(new ExcursionRefEvent.InfoItemStateChanged(id));
    }

    /** A content change: the catch-all state event (via {@link #touch()}) plus the content-specific event. */
    private void contentTouched() {
        touch();
        registerEvent(new ExcursionRefEvent.InfoItemContentChanged(id));
    }
}
