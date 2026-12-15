package com.example.demo;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

/**
 * What the hidden tests tell the harness besides pass or fail, as one JSON object per line in
 * target/benchmark-report.jsonl: the stage a behaviour test method reached (written <em>before</em> the thing it
 * names happens, so a crash inside it still leaves the stage), and observations a test reports without judging
 * them (R1 the dependency direction, R2 the isolation diagnostic). The harness reads the file after the run.
 */
final class BenchmarkStages {
    static final Path FILE = Path.of("target", "benchmark-report.jsonl");

    /** Both cards answered 200 at baseline; nothing of the repair was exercised yet. */
    static final String FIXTURE = "fixture established";
    /** The operation under test is about to be invoked. */
    static final String OPERATION = "operation attempted";
    /** The assertion on the response and the awaited card is about to run. */
    static final String PROPERTY = "property checked";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private BenchmarkStages() {
    }

    static void stage(Class<?> test, String method, String stage) {
        Map<String, Object> line = new LinkedHashMap<>();
        line.put("kind", "stage");
        line.put("class", test.getSimpleName());
        line.put("method", method);
        line.put("stage", stage);
        write(line);
    }

    static void report(Class<?> test, String name, Object data) {
        Map<String, Object> line = new LinkedHashMap<>();
        line.put("kind", "report");
        line.put("class", test.getSimpleName());
        line.put("name", name);
        line.put("data", data);
        write(line);
    }

    private static synchronized void write(Map<String, Object> line) {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, JSON.writeValueAsString(line) + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
