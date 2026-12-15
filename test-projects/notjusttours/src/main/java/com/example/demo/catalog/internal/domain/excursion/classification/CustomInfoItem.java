package com.example.demo.catalog.internal.domain.excursion.classification;

import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/**
 * An info-item line an excursion <em>owns</em> rather than references: an inclusion, exclusion or what-to-bring
 * phrase written for this one excursion ("Lunch at the Nubian village"), invisible to every other excursion and
 * absent from the shared {@code excursionref} list by construction — it lives only in this excursion's row.
 *
 * <p>Sits beside the shared references ({@code infoItemIds}) on {@link ExcursionRefAssignments}; the read side
 * merges the two into one info block, so the storefront cannot tell a custom line from a shared one. Same
 * shape rules as a shared item: a per-language text with English required, no blank translation, and at most
 * {@value #MAX_LENGTH} characters each. {@link InfoKind#NOTICE} is refused — notices stay curated.
 *
 * <p>The {@code id} is minted by {@link #create} and is stable across edits ({@link #with}), so an editor can
 * address the line it is changing. Persisted only as a JSON element — a plain record, not {@code @Embeddable}: an
 * embeddable in a {@code @JdbcTypeCode(JSON)} column routes Hibernate through its structured-JSON serializer
 * instead of the Jackson {@code FormatMapper}, which mis-maps our value objects.
 */
public record CustomInfoItem(UUID id, InfoKind kind, Translated<String> text) implements Serializable {

    /** Maximum length of one translation, in characters — the same budget a shared info item gets. */
    public static final int MAX_LENGTH = 250;

    public CustomInfoItem {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(kind, "kind must not be null");
        Objects.requireNonNull(text, "text must not be null");
        if (!kind.customAuthorable()) {
            throw new ExcursionException.InvalidContent(
                    "a custom info item cannot be a " + kind + " — notices are shared references only");
        }
        if (text.getExact(Language.ENGLISH).isEmpty()) {
            throw new ExcursionException.InvalidContent("an English text is required for a custom info item");
        }
        text.raw().forEach((language, value) -> {
            if (value == null || value.isBlank()) {
                throw new ExcursionException.InvalidContent(
                        "custom info item text must not be blank (" + language + ")");
            }
            if (value.length() > MAX_LENGTH) {
                throw new ExcursionException.InvalidContent(
                        "custom info item text must not exceed " + MAX_LENGTH + " characters (" + language + ")");
            }
        });
    }

    /** A new line with a freshly minted id. */
    public static CustomInfoItem create(InfoKind kind, Translated<String> text) {
        return new CustomInfoItem(UUID.randomUUID(), kind, text);
    }

    /** This line re-authored — same id, new kind and text (each validated exactly as on creation). */
    public CustomInfoItem with(InfoKind kind, Translated<String> text) {
        return new CustomInfoItem(id, kind, text);
    }
}
