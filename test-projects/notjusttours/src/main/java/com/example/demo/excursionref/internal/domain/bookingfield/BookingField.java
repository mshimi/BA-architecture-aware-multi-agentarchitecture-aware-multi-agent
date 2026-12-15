package com.example.demo.excursionref.internal.domain.bookingfield;

import com.example.demo.excursionref.BookingFieldType;
import com.example.demo.excursionref.ExcursionRefEvent;
import com.example.demo.excursionref.PrefillSource;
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
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Aggregate root for a booking field — an admin-defined reusable customer-data field. Identified by a UUID,
 * with a unique {@code code}, a {@link BookingFieldType}, optional select options, and translatable label /
 * placeholder / help text. Every mutation registers a {@link ExcursionRefEvent.BookingFieldStateChanged};
 * content changes (create / content / config) also register a {@link ExcursionRefEvent.BookingFieldContentChanged}.
 */
@Entity
@Table(name = "excursion_booking_fields")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BookingField extends AbstractAggregateRoot<BookingField> {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BookingFieldType type;

    @Convert(converter = SelectOptionsConverter.class)
    @Column(name = "select_options", length = 4000)
    private List<String> selectOptions;

    @Convert(converter = TranslatedStringConverter.class)
    @Column(nullable = false, length = 4000)
    private Translated<String> label;

    @Convert(converter = TranslatedStringConverter.class)
    @Column(length = 4000)
    private Translated<String> placeholder;

    @Convert(converter = TranslatedStringConverter.class)
    @Column(name = "help_text", length = 4000)
    private Translated<String> helpText;

    /**
     * Where the field's value is pre-filled from at booking time; {@link PrefillSource#NONE} = no pre-fill. The
     * column is nullable so legacy rows may hold {@code null}; the aggregate never writes {@code null} (register
     * coerces to {@link PrefillSource#NONE}; updateContent keeps the current value when omitted, normalizing a
     * legacy {@code null} to NONE), and reads coalesce null → NONE.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "prefill_source")
    private PrefillSource prefillSource;

    private boolean active;

    @Column(name = "sort_order")
    private int sortOrder;

    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;

    /** Register a new (inactive) booking field. */
    public static BookingField register(String code, BookingFieldType type, List<String> selectOptions,
                                        Translated<String> label, Translated<String> placeholder,
                                        Translated<String> helpText, PrefillSource prefillSource, int sortOrder,
                                        String createdBy) {
        BookingField field = new BookingField();
        field.id = UUID.randomUUID();
        field.code = requireCode(code);
        field.type = Objects.requireNonNull(type, "type");
        field.selectOptions = optionsFor(type, selectOptions);
        field.label = Objects.requireNonNull(label, "label");
        field.placeholder = placeholder;
        field.helpText = helpText;
        field.prefillSource = prefillSource == null ? PrefillSource.NONE : prefillSource;
        field.sortOrder = sortOrder;
        field.active = false;
        field.createdBy = createdBy;
        Instant now = Instant.now();
        field.createdAt = now;
        field.updatedAt = now;
        field.registerEvent(new ExcursionRefEvent.BookingFieldStateChanged(field.id));
        field.registerEvent(new ExcursionRefEvent.BookingFieldContentChanged(field.id));
        return field;
    }

    /**
     * Update the label and, optionally, its companion content. PATCH semantics — an <em>omitted</em>
     * ({@code null}) companion keeps its current value; data is only replaced by an explicit value:
     * clear a text by sending it empty ({@code {}}), clear the prefill by sending
     * {@link PrefillSource#NONE}. (Previously a {@code null} companion silently erased the value.)
     */
    public void updateContent(Translated<String> label, Translated<String> placeholder, Translated<String> helpText,
                              PrefillSource prefillSource) {
        this.label = Objects.requireNonNull(label, "label");
        this.placeholder = resolveText(this.placeholder, placeholder);
        this.helpText = resolveText(this.helpText, helpText);
        this.prefillSource = prefillSource != null ? prefillSource
                : (this.prefillSource == null ? PrefillSource.NONE : this.prefillSource); // normalize legacy null rows
        contentTouched();
    }

    /**
     * Change the field's input type and/or its options. PATCH semantics for an option-carrying type:
     * omitted ({@code null}) options keep the current list when the type is unchanged, and are rejected
     * when switching <em>to</em> an option-carrying type (a SELECT without options would be unusable —
     * previously this silently wiped the list). An explicitly empty list is rejected for the same reason.
     * Non-option types always carry no options.
     */
    public void configure(BookingFieldType type, List<String> selectOptions) {
        Objects.requireNonNull(type, "type");
        List<String> resolved;
        if (!type.hasOptions()) {
            resolved = List.of();
        } else if (selectOptions == null) {
            if (this.type != type) {
                throw new IllegalArgumentException(
                        "selectOptions are required when changing the type to " + type);
            }
            resolved = this.selectOptions;
        } else {
            resolved = selectOptions.stream().map(String::trim).filter(value -> !value.isBlank()).toList();
            if (resolved.isEmpty()) {
                throw new IllegalArgumentException("a " + type + " field needs at least one option");
            }
        }
        this.type = type;
        this.selectOptions = resolved;
        contentTouched();
    }

    /** PATCH text resolution: {@code null} = keep the current value; explicitly empty = clear; else replace. */
    private static Translated<String> resolveText(Translated<String> current, Translated<String> incoming) {
        if (incoming == null) {
            return current;
        }
        return incoming.raw().isEmpty() ? null : incoming;
    }

    /** Re-position the field in admin/checkout ordering. No-op when unchanged. */
    public void changeSortOrder(int sortOrder) {
        if (this.sortOrder != sortOrder) {
            this.sortOrder = sortOrder;
            touch();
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

    private void touch() {
        this.updatedAt = Instant.now();
        registerEvent(new ExcursionRefEvent.BookingFieldStateChanged(id));
    }

    /** A content change: the catch-all state event (via {@link #touch()}) plus the content-specific event. */
    private void contentTouched() {
        touch();
        registerEvent(new ExcursionRefEvent.BookingFieldContentChanged(id));
    }

    /**
     * Options are only kept for option-carrying types (SELECT), which must have at least one —
     * a SELECT with zero options would render an unusable empty dropdown at checkout, so it is
     * rejected at registration exactly as {@link #configure} rejects it later.
     */
    private static List<String> optionsFor(BookingFieldType type, List<String> options) {
        if (!type.hasOptions()) {
            return List.of();
        }
        List<String> cleaned = options == null
                ? List.of()
                : options.stream().map(String::trim).filter(value -> !value.isBlank()).toList();
        if (cleaned.isEmpty()) {
            throw new IllegalArgumentException("a " + type + " field needs at least one option");
        }
        return cleaned;
    }

    private static String requireCode(String code) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("code is required");
        }
        return code;
    }
}
