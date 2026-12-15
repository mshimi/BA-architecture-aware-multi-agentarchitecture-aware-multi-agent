package com.example.demo.customer.internal.domain.profile;

import com.example.demo.customer.ContactChannel;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Arrays;
import java.util.List;

/**
 * Persists a customer's ranked {@link ContactChannel} list as one comma-separated column
 * ({@code "WHATSAPP,EMAIL"}).
 *
 * <p>A converter rather than a {@code jsonb} column because this list lives inside the
 * {@link CommunicationPreferences} {@code @Embeddable}, and Hibernate routes a JSON column on an embeddable
 * through its structured-JSON path instead of the shared Jackson mapper — the value would not round-trip the
 * way every other JSON value object in this codebase does. A short, closed, ordered enum list does not need
 * JSON anyway: the text stays readable in the database and greppable in a query.
 *
 * <p>Unknown codes are dropped on read rather than throwing. A channel retired from the enum must not make an
 * existing customer's profile unloadable — they simply lose that entry, and the class invariant puts
 * {@code EMAIL} back if the list empties.
 */
@Converter
public class ContactChannelsConverter implements AttributeConverter<List<ContactChannel>, String> {

    private static final String SEPARATOR = ",";

    @Override
    public String convertToDatabaseColumn(List<ContactChannel> channels) {
        if (channels == null || channels.isEmpty()) {
            return null;
        }
        return channels.stream().map(Enum::name).reduce((a, b) -> a + SEPARATOR + b).orElse(null);
    }

    @Override
    public List<ContactChannel> convertToEntityAttribute(String column) {
        if (column == null || column.isBlank()) {
            return List.of();
        }
        return Arrays.stream(column.split(SEPARATOR))
                .map(String::trim)
                .filter(code -> !code.isEmpty())
                .map(ContactChannelsConverter::parse)
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    /** A stored code, or {@code null} when the enum no longer has it — see the class note. */
    private static ContactChannel parse(String code) {
        try {
            return ContactChannel.valueOf(code);
        } catch (IllegalArgumentException retired) {
            return null;
        }
    }
}
