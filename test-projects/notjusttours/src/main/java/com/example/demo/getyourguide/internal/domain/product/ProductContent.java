package com.example.demo.getyourguide.internal.domain.product;

import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Channel editorial snapshot using the platform's multilingual value object. Empty drafts are valid. */
public record ProductContent(Translated<String> title, Translated<String> description, List<UUID> mediaIds) {
    public ProductContent {
        title = title == null ? new Translated<>(Map.of()) : title;
        description = description == null ? new Translated<>(Map.of()) : description;
        mediaIds = mediaIds == null ? List.of() : List.copyOf(mediaIds);
        validateText(title, 300, "title");
        validateText(description, 30000, "description");
        if (mediaIds.size() > 100 || mediaIds.stream().distinct().count() != mediaIds.size())
            throw new IllegalArgumentException("Select at most 100 distinct media items");
    }

    public static ProductContent empty() { return new ProductContent(null, null, List.of()); }

    static void validateText(Translated<String> text, int max, String field) {
        if (text.raw().values().stream().anyMatch(value -> value.length() > max))
            throw new IllegalArgumentException(field + " translation exceeds " + max + " characters");
    }
}
