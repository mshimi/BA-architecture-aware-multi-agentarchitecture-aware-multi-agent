package com.example.demo.shared.domain.i18n;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Persists a {@link Translated}{@code <String>} (a per-{@link com.example.demo.language.Language} string) as
 * a single JSON-text column, reusing {@code Translated}'s {@code @JsonValue}/{@code @JsonCreator} so the
 * stored shape is just the {@code {lang: value}} map. Reusable by any module with a translatable text field;
 * apply per field with {@code @Convert(converter = TranslatedStringConverter.class)}.
 *
 * <p>Stored as portable JSON text (works on H2 in tests and Postgres in production). {@code null}
 * round-trips to {@code null}. (Jackson 3 throws unchecked, so no checked-exception handling is needed.)
 */
@Converter
public class TranslatedStringConverter implements AttributeConverter<Translated<String>, String> {

    private static final ObjectMapper MAPPER = JsonMapper.builder().build();
    private static final TypeReference<Translated<String>> TYPE = new TypeReference<>() {
    };

    @Override
    public String convertToDatabaseColumn(Translated<String> attribute) {
        return attribute == null ? null : MAPPER.writeValueAsString(attribute);
    }

    @Override
    public Translated<String> convertToEntityAttribute(String dbData) {
        return (dbData == null || dbData.isBlank()) ? null : MAPPER.readValue(dbData, TYPE);
    }
}
