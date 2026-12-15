package com.example.demo;

import static org.assertj.core.api.Assertions.fail;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.temporal.Temporal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Golden master of the benchmark: the original program decides what is right. A test describes what it saw
 * ({@link #observe}); {@link #check} compares that with what the original program showed.
 *
 * <p>With the environment variable BENCHMARK_RECORD=1 the observations are written to
 * src/test/resources/benchmark/&lt;task&gt;/&lt;name&gt;.json instead. That is done once, on the original
 * project; the file then goes with the hidden tests.
 *
 * <p>Values that change on every run are replaced: fields named "id", times and dates (also ISO-8601 ones inside
 * strings, as JSON carries them), and UUIDs.
 */
final class BenchmarkGoldenMaster {
    private static final String UUID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
    private static final String TIME_PATTERN = "\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d+)?(Z|[+-]\\d{2}:\\d{2})?";
    private static final String DATE_PATTERN = "\\d{4}-\\d{2}-\\d{2}";
    private static final int MAX_DEPTH = 8;

    private final String task;
    private final String name;
    private final Map<String, Object> observations = new LinkedHashMap<>();

    BenchmarkGoldenMaster(String task, String name) {
        this.task = task;
        this.name = name;
    }

    /** Adds what one step of the test saw, in the order of the steps. */
    void observe(String step, Object observation) {
        observations.put(step, snapshot(observation, 0));
    }

    /** Records the observations, or compares them with the recorded ones. */
    void check() throws IOException {
        String actual = json(observations, "") + "\n";
        String resource = "/benchmark/" + task + "/" + name + ".json";
        if ("1".equals(System.getenv("BENCHMARK_RECORD"))) {
            Path file = Path.of("src/test/resources" + resource);
            Files.createDirectories(file.getParent());
            Files.writeString(file, actual, StandardCharsets.UTF_8);
            return;
        }
        try (InputStream input = BenchmarkGoldenMaster.class.getResourceAsStream(resource)) {
            if (input == null) {
                fail("no golden file " + resource + "; record it on the original project with BENCHMARK_RECORD=1");
                return;
            }
            String expected = new String(input.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
            if (!expected.equals(actual)) {
                fail("the behavior differs from the original program:\n" + firstDifference(expected, actual));
            }
        }
    }

    /** Turns a value into plain maps, lists and strings. */
    static Object snapshot(Object value, int depth) {
        if (value == null) {
            return null;
        }
        if (value instanceof String text) {
            return text.replaceAll(UUID_PATTERN, "<uuid>")
                    .replaceAll(TIME_PATTERN, "<time>")
                    .replaceAll(DATE_PATTERN, "<date>");
        }
        if (value instanceof Number || value instanceof Boolean || value instanceof Character) {
            return value.toString();
        }
        if (value instanceof Enum<?> constant) {
            return constant.name();
        }
        if (value instanceof Temporal || value instanceof Date) {
            return "<time>";
        }
        if (depth > MAX_DEPTH) {
            return "<too deep>";
        }
        if (value instanceof Optional<?> optional) {
            return snapshot(optional.orElse(null), depth + 1);
        }
        if (value instanceof Collection<?> collection) {
            List<Object> list = new ArrayList<>();
            for (Object item : collection) {
                list.add(snapshot(item, depth + 1));
            }
            return list;
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> result = new TreeMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String key = String.valueOf(entry.getKey());
                if (!key.equals("id")) {
                    result.put(key, snapshot(entry.getValue(), depth + 1));
                }
            }
            return result;
        }
        return fields(value, depth);
    }

    /** The fields of an object (or the components of a record), sorted by name, without "id". */
    private static Map<String, Object> fields(Object value, int depth) {
        Map<String, Object> result = new TreeMap<>();
        Class<?> type = value.getClass();
        if (type.isRecord()) {
            for (RecordComponent component : type.getRecordComponents()) {
                if (!component.getName().equals("id")) {
                    result.put(component.getName(), snapshot(read(component, value), depth + 1));
                }
            }
            return result;
        }
        for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())
                        || field.isSynthetic()
                        || field.getName().equals("id")) {
                    continue;
                }
                field.setAccessible(true);
                try {
                    result.put(field.getName(), snapshot(field.get(value), depth + 1));
                } catch (IllegalAccessException e) {
                    result.put(field.getName(), "<not readable>");
                }
            }
        }
        return result;
    }

    private static Object read(RecordComponent component, Object value) {
        try {
            component.getAccessor().setAccessible(true);
            return component.getAccessor().invoke(value);
        } catch (ReflectiveOperationException e) {
            return "<not readable>";
        }
    }

    /** Writes a snapshot as indented JSON. */
    static String json(Object value, String indent) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Map<?, ?> map) {
            if (map.isEmpty()) {
                return "{}";
            }
            StringBuilder text = new StringBuilder("{\n");
            int i = 0;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                text.append(indent)
                        .append("  ")
                        .append(quote(String.valueOf(entry.getKey())))
                        .append(": ");
                text.append(json(entry.getValue(), indent + "  "));
                text.append(++i < map.size() ? ",\n" : "\n");
            }
            return text.append(indent).append("}").toString();
        }
        if (value instanceof List<?> list) {
            if (list.isEmpty()) {
                return "[]";
            }
            StringBuilder text = new StringBuilder("[\n");
            for (int i = 0; i < list.size(); i++) {
                text.append(indent).append("  ").append(json(list.get(i), indent + "  "));
                text.append(i + 1 < list.size() ? ",\n" : "\n");
            }
            return text.append(indent).append("]").toString();
        }
        return quote(value.toString());
    }

    private static String quote(String text) {
        StringBuilder result = new StringBuilder("\"");
        for (char c : text.toCharArray()) {
            switch (c) {
                case '"' -> result.append("\\\"");
                case '\\' -> result.append("\\\\");
                case '\n' -> result.append("\\n");
                case '\r' -> result.append("\\r");
                case '\t' -> result.append("\\t");
                default -> result.append(c);
            }
        }
        return result.append('"').toString();
    }

    /** The first line where two texts differ, with the five lines before it. */
    private static String firstDifference(String expected, String actual) {
        String[] want = expected.split("\n");
        String[] got = actual.split("\n");
        for (int i = 0; i < Math.min(want.length, got.length); i++) {
            if (!want[i].equals(got[i])) {
                StringBuilder text = new StringBuilder();
                for (int j = Math.max(0, i - 5); j < i; j++) {
                    text.append("  ").append(want[j]).append("\n");
                }
                return text.append("- original: ")
                        .append(want[i])
                        .append("\n+ now:      ")
                        .append(got[i])
                        .toString();
            }
        }
        return "the original has " + want.length + " lines, now " + got.length;
    }
}
