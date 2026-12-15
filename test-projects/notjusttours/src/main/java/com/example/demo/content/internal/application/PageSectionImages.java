package com.example.demo.content.internal.application;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.shared.infrastructure.SharedJsonMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Sets or clears the image id at an arbitrary slot inside a page's typed sections — flexible enough for <em>any</em>
 * image in <em>any</em> section (e.g. the hero {@code background}, a service card's {@code cards/0/background}) with no
 * per-section code. It works on the sections' JSON form (a mutable {@code Map}/{@code List} tree), navigating a slash
 * path within the section keyed by {@code sectionKey}, then rebuilds the typed sections. Existing {@code alt} text on
 * the slot is preserved across an image swap.
 */
final class PageSectionImages {

    private static final JsonMapper MAPPER = SharedJsonMapper.INSTANCE;
    private static final TypeReference<List<Section>> SECTION_LIST = new TypeReference<>() {};
    private static final TypeReference<List<Map<String, Object>>> MAP_LIST = new TypeReference<>() {};

    private PageSectionImages() {
    }

    /** The rebuilt sections after an edit, plus the media id that was in the slot before (null if it was empty). */
    record Edit(List<Section> sections, UUID previousMediaId) {
    }

    /** Point the slot at {@code mediaId}, keeping any existing alt text. */
    static Edit setImage(List<Section> sections, String sectionKey, String path, UUID mediaId) {
        return edit(sections, sectionKey, path, mediaId);
    }

    /** Empty the slot (set it to {@code null}). */
    static Edit clearImage(List<Section> sections, String sectionKey, String path) {
        return edit(sections, sectionKey, path, null);
    }

    private static Edit edit(List<Section> sections, String sectionKey, String path, UUID mediaId) {
        List<Map<String, Object>> maps = toMaps(sections);
        Map<String, Object> section = findSection(maps, sectionKey);
        String[] segments = split(path);

        Object parent = section;
        for (int i = 0; i < segments.length - 1; i++) {
            parent = child(parent, segments[i], path);
        }
        String last = segments[segments.length - 1];

        Object existing = child(parent, last, path);
        UUID previous = imageId(existing);
        setChild(parent, last, imageValue(mediaId, existing), path);

        return new Edit(toSections(maps), previous);
    }

    private static Object imageValue(UUID mediaId, Object existing) {
        if (mediaId == null) {
            return null;
        }
        Map<String, Object> image = new LinkedHashMap<>();
        image.put("id", mediaId.toString());
        image.put("alt", existing instanceof Map<?, ?> map ? map.get("alt") : null);
        return image;
    }

    private static List<Map<String, Object>> toMaps(List<Section> sections) {
        return MAPPER.readValue(MAPPER.writerFor(SECTION_LIST).writeValueAsString(sections), MAP_LIST);
    }

    private static List<Section> toSections(List<Map<String, Object>> maps) {
        return MAPPER.readValue(MAPPER.writeValueAsString(maps), SECTION_LIST);
    }

    private static Map<String, Object> findSection(List<Map<String, Object>> maps, String sectionKey) {
        return maps.stream()
                .filter(map -> sectionKey.equals(map.get("key")))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No section '" + sectionKey + "' on this page"));
    }

    private static String[] split(String path) {
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("image path is required");
        }
        return path.split("/");
    }

    private static Object child(Object container, String segment, String path) {
        if (container instanceof Map<?, ?> map) {
            return map.get(segment);
        }
        if (container instanceof List<?> list) {
            int index = index(segment, path);
            require(index >= 0 && index < list.size(), "index out of range in '" + path + "'");
            return list.get(index);
        }
        throw new IllegalArgumentException("cannot navigate '" + segment + "' in '" + path + "'");
    }

    @SuppressWarnings("unchecked")
    private static void setChild(Object container, String segment, Object value, String path) {
        if (container instanceof Map<?, ?> map) {
            ((Map<String, Object>) map).put(segment, value);
            return;
        }
        if (container instanceof List<?> list) {
            int index = index(segment, path);
            require(index >= 0 && index < list.size(), "index out of range in '" + path + "'");
            ((List<Object>) list).set(index, value);
            return;
        }
        throw new IllegalArgumentException("cannot set '" + segment + "' in '" + path + "'");
    }

    private static int index(String segment, String path) {
        try {
            return Integer.parseInt(segment);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("expected a list index but got '" + segment + "' in '" + path + "'");
        }
    }

    private static UUID imageId(Object image) {
        if (image instanceof Map<?, ?> map && map.get("id") instanceof String id && !id.isBlank()) {
            return UUID.fromString(id);
        }
        return null;
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }
}
