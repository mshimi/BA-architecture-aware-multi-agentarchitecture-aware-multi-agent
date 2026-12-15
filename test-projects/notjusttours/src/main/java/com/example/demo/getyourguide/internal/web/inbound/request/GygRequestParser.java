package com.example.demo.getyourguide.internal.web.inbound.request;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * The one seam between the request DTOs and the domain: turns wire strings into domain values and throws
 * {@link IllegalArgumentException} — {@code VALIDATION_FAILURE} — when they cannot be. Also owns the wire's
 * date-time spelling (local time with offset, seconds always present), shared by requests and answers.
 */
public final class GygRequestParser {

    private static final DateTimeFormatter ISO_WITH_SECONDS = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx");

    private GygRequestParser() {
    }

    public static <T> T requireData(T data) {
        if (data == null) {
            throw new IllegalArgumentException("the request body needs a 'data' object");
        }
        return data;
    }

    public static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " is required");
        }
        return value.strip();
    }

    public static OffsetDateTime parseDateTime(String value, String name) {
        try {
            return OffsetDateTime.parse(requireText(value, name));
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(name + " must be ISO 8601 with an offset, e.g. 2026-09-10T07:00:00+03:00");
        }
    }

    public static String format(OffsetDateTime value) {
        return ISO_WITH_SECONDS.format(value);
    }

}
