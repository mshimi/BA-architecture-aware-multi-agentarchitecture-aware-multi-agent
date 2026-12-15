package com.example.demo.shared.infrastructure;

import org.hibernate.type.descriptor.WrapperOptions;
import org.hibernate.type.descriptor.java.JavaType;
import org.hibernate.type.format.FormatMapper;
import tools.jackson.databind.ObjectMapper;

/**
 * A Hibernate {@link FormatMapper} for {@code @JdbcTypeCode(SqlTypes.JSON)} columns, backed by Jackson 3
 * ({@code tools.jackson}).
 *
 * <p>Hibernate's built-in JSON mapper only auto-detects Jackson 2 ({@code com.fasterxml.jackson.databind}) or a
 * JSONB provider (Yasson) on the class path — neither is present here, since this project runs on Spring Boot 4 /
 * Jackson 3. Without a mapper Hibernate fails any JSON read/write with "Could not find a FormatMapper for the JSON
 * format". This bridges to the Jackson 3 mapper the rest of the code already uses, so it honors the
 * {@code @JsonValue}/{@code @JsonCreator} on our value objects and produces the same stored shape as
 * {@link com.example.demo.shared.domain.i18n.TranslatedStringConverter}. Registered by {@link HibernateJsonConfig}.
 */
public class JacksonJsonFormatMapper implements FormatMapper {

    private final ObjectMapper mapper;

    public JacksonJsonFormatMapper(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T fromString(CharSequence charSequence, JavaType<T> javaType, WrapperOptions wrapperOptions) {
        if (javaType.getJavaTypeClass() == String.class) {
            return (T) charSequence.toString();
        }
        // Jackson 3 throws unchecked (JacksonException), so no checked handling is needed.
        return mapper.readValue(charSequence.toString(), mapper.constructType(javaType.getJavaType()));
    }

    @Override
    public <T> String toString(T value, JavaType<T> javaType, WrapperOptions wrapperOptions) {
        if (javaType.getJavaTypeClass() == String.class) {
            return (String) value;
        }
        // Serialize with the DECLARED type (not a bare writeValueAsString(value)) so Jackson emits the
        // @JsonTypeInfo discriminator for polymorphic element types — e.g. a List<Section> whose elements are
        // Hero/Services/…. A bare call erases the element type, dropping the `type` tag, and the value then fails
        // to read back via fromString. For non-polymorphic columns the output is identical.
        return mapper.writerFor(mapper.constructType(javaType.getJavaType())).writeValueAsString(value);
    }
}
