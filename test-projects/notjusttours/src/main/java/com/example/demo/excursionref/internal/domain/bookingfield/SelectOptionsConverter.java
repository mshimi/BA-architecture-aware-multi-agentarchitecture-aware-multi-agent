package com.example.demo.excursionref.internal.domain.bookingfield;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.List;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Persists a {@code BookingField}'s select options (a {@code List<String>}) as a single JSON-text column —
 * portable across H2/Postgres, and simple to project into the read view as a basic attribute. {@code null}
 * round-trips to {@code null}.
 */
@Converter
public class SelectOptionsConverter implements AttributeConverter<List<String>, String> {

    private static final ObjectMapper MAPPER = JsonMapper.builder().build();
    private static final TypeReference<List<String>> TYPE = new TypeReference<>() {
    };

    @Override
    public String convertToDatabaseColumn(List<String> attribute) {
        return (attribute == null || attribute.isEmpty()) ? null : MAPPER.writeValueAsString(attribute);
    }

    @Override
    public List<String> convertToEntityAttribute(String dbData) {
        return (dbData == null || dbData.isBlank()) ? List.of() : MAPPER.readValue(dbData, TYPE);
    }
}
