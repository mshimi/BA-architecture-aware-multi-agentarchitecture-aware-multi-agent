package com.example.demo.transferref.internal.domain.transferextra;

import com.example.demo.shared.domain.i18n.Translated;
import jakarta.persistence.Embeddable;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * The translated content of a {@link TransferExtra} — its {@code title} and {@code description} bundled into one
 * embeddable value object. Each is a per-language {@code Translated<String>} persisted as its own JSON column.
 * Built via {@link #of(Translated, Translated)} ({@code title} required, {@code description} optional). No getters
 * (the read side projects the columns directly).
 */
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TransferExtraContent {

    @JdbcTypeCode(SqlTypes.JSON)
    private Translated<String> title;

    @JdbcTypeCode(SqlTypes.JSON)
    private Translated<String> description;

    public static TransferExtraContent of(Translated<String> title, Translated<String> description) {
        TransferExtraContent content = new TransferExtraContent();
        content.title = Objects.requireNonNull(title, "title");
        content.description = description;
        return content;
    }
}
