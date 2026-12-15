package com.example.demo.shared.infrastructure;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.cfg.JsonNodeFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * A short, stable fingerprint of a payload — the same bytes in, the same string out, in <strong>any</strong> JVM run.
 * Used to version cacheable read surfaces: a client compares the fingerprint it holds against the one the server
 * reports, and refetches only when they differ.
 *
 * <p><strong>Why this cannot simply be {@code mapper.writeValueAsString(payload).hashCode()}.</strong> Our translated
 * values are {@link com.example.demo.shared.domain.i18n.Translated}, which wraps its map in {@code Map.copyOf}. The
 * JDK's immutable maps salt their iteration order with a value derived from {@code System.nanoTime()} at class-init,
 * so the <em>same</em> map serializes its keys in a <em>different</em> order in every process. A digest built on the
 * default serialization would therefore change on every restart, telling every client to refetch everything after
 * each deploy — the precise failure a content version exists to avoid.
 *
 * <p>The fix is to canonicalize before hashing: convert to a tree, then write it with
 * {@link JsonNodeFeature#WRITE_PROPERTIES_SORTED}, which orders object properties by name at <em>every</em> nesting
 * level. That covers records, maps and nested sections alike, rather than only the map layer. Array order is
 * deliberately preserved — for page sections and the language list, order is content.
 *
 * <p>Equality is the only operation on the result; it carries no ordering and says nothing about which of two values
 * is newer. That is sufficient for cache validation and is what lets the value be derived purely from state, so every
 * instance of the application computes the same one.
 */
public final class CanonicalDigest {

    /**
     * Plain Jackson 3 defaults plus sorted property output — the same baseline as {@link SharedJsonMapper#INSTANCE},
     * which this deliberately does not reuse: enabling a serialization feature there would change how values are
     * written to the {@code jsonb} columns, and this class must never influence what is stored.
     */
    private static final JsonMapper CANONICAL = JsonMapper.builder()
            .enable(JsonNodeFeature.WRITE_PROPERTIES_SORTED)
            .build();

    /** Hex characters kept. 16 is 64 bits — far past the point where an accidental collision is plausible here. */
    private static final int LENGTH = 16;

    private CanonicalDigest() {
    }

    /** The fingerprint of {@code payload}, as lowercase hex. */
    public static String of(Object payload) {
        JsonNode tree = CANONICAL.valueToTree(payload);
        byte[] canonical = CANONICAL.writeValueAsString(tree).getBytes(StandardCharsets.UTF_8);
        return HexFormat.of().formatHex(sha256(canonical)).substring(0, LENGTH);
    }

    private static byte[] sha256(byte[] input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input);
        } catch (NoSuchAlgorithmException e) {
            // Every conformant JRE ships SHA-256; if it is missing the platform is broken, not the caller.
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
