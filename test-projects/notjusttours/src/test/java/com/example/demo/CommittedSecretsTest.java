package com.example.demo;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Regression guard for CC-6: no credential may be committed in {@code src/main/resources}. Real Stripe test keys
 * and the frontend shared key used to live in {@code application-dev.properties}; they now come from environment
 * variables or the untracked {@code config/application-dev.properties} (template:
 * {@code config/application-dev.properties.example}).
 *
 * <p>This is a plain file scan, not a Spring test — it must fail on a re-committed secret whether or not the
 * property is ever read. Placeholder references ({@code ${STRIPE_SECRET_KEY:}}) and blank values are fine: they
 * carry no secret. {@code spring.datasource.password} is deliberately out of scope — it is the throwaway
 * credential of the local {@code compose.yaml} Postgres, published in that file by design.
 */
class CommittedSecretsTest {

    private static final Path RESOURCES = Path.of("src/main/resources");

    /** Vendor key prefixes that are secret wherever they appear — Stripe secret/restricted keys and webhook signing secrets. */
    private static final List<String> SECRET_LITERALS = List.of("sk_test_", "sk_live_", "rk_test_", "rk_live_", "whsec_");

    /** {@code some.thing.secret=value} / {@code ...-key=value}, capturing the assigned value. */
    private static final Pattern SECRET_ASSIGNMENT =
            Pattern.compile("(?m)^\\s*([\\w.\\-]*(?:secret|password|api-key|private-key)[\\w.\\-]*)\\s*=(.*)$");

    /** Property keys that legitimately hold a committed value despite matching the key pattern above. */
    private static final List<String> ALLOWED_KEYS = List.of(
            "spring.datasource.password", // local compose.yaml Postgres — published by design
            "app.jwt.private-key", // a PEM *location* (file:./config/jwt/...), not the key material
            // The dev-profile cron key: DevProfileGuard refuses to boot the dev profile on Cloud Run, so this
            // value can never guard anything but localhost — the compose-password rationale, applied again.
            "app.cron.secret");

    @Test
    @DisplayName("no committed secrets in src/main/resources")
    void noCommittedSecrets() throws IOException {
        List<String> violations = new ArrayList<>();

        for (Path file : propertyFiles()) {
            String content = uncommented(Files.readString(file));

            for (String literal : SECRET_LITERALS) {
                if (content.contains(literal)) {
                    violations.add(file + " contains a '" + literal + "…' credential");
                }
            }

            SECRET_ASSIGNMENT.matcher(content).results().forEach(match -> {
                String key = match.group(1);
                String value = match.group(2).trim();
                if (!ALLOWED_KEYS.contains(key) && !value.isEmpty() && !value.startsWith("${")) {
                    violations.add(file + " assigns a literal value to '" + key
                            + "' — supply it via an env-var placeholder or config/application-dev.properties");
                }
            });
        }

        assertThat(violations)
                .as("committed credentials (CC-6) — rotate the exposed value, then move it out of the tracked file")
                .isEmpty();
    }

    /**
     * Drops comment lines. The property files document the shapes they expect ("sk_test_… / sk_live_…"), and a
     * comment cannot leak a credential — only an assignment can.
     */
    private static String uncommented(String content) {
        return content.lines()
                .filter(line -> !line.stripLeading().startsWith("#") && !line.stripLeading().startsWith("!"))
                .collect(Collectors.joining("\n"));
    }

    private static List<Path> propertyFiles() throws IOException {
        try (Stream<Path> tree = Files.walk(RESOURCES)) {
            return tree.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".properties"))
                    .toList();
        }
    }
}
