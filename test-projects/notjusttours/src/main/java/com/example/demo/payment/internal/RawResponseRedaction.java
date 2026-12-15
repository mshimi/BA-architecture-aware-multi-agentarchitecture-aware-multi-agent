package com.example.demo.payment.internal;

import com.example.demo.shared.infrastructure.SharedJsonMapper;
import java.util.Set;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Strips the personal data out of a raw Stripe payload before it is stored (F9).
 *
 * <p>The raw {@code PaymentIntent} JSON is a fine audit record of what Stripe answered — but it carries the
 * customer's billing name, email, address and a live unauthenticated receipt link, duplicated outside
 * Stripe forever. Everything the ledger actually needs (ids, amounts, fee/net, card brand/last4) is already
 * extracted into its own columns, so the raw copy keeps its <em>shape</em> here and loses its <em>people</em>:
 * the PII keys below are removed recursively, wherever they appear.
 *
 * <p>Fail-closed: JSON that cannot be parsed is replaced by a sentinel rather than stored raw — a broken
 * payload must never smuggle PII past the redaction.
 */
final class RawResponseRedaction {

    /** What redaction leaves behind when the payload could not even be parsed. */
    static final String UNPARSEABLE = "{\"redacted\":\"unparseable\"}";

    /**
     * Keys removed wherever they appear. {@code billing_details}/{@code customer}/{@code shipping} are the
     * PII subtrees Stripe nests; the scalar keys catch the same facts when they surface at other levels
     * (e.g. {@code receipt_email} on the intent, {@code name} inside owner blocks).
     */
    private static final Set<String> PII_KEYS = Set.of(
            "billing_details", "customer", "shipping", "receipt_email", "receipt_url",
            "email", "name", "phone", "address");

    private RawResponseRedaction() {
    }

    /** The same JSON with every PII key removed — or the sentinel when it does not parse. Null stays null. */
    static String redact(String rawJson) {
        if (rawJson == null) {
            return null;
        }
        try {
            JsonNode tree = SharedJsonMapper.INSTANCE.readTree(rawJson);
            strip(tree);
            return SharedJsonMapper.INSTANCE.writeValueAsString(tree);
        } catch (RuntimeException e) {
            return UNPARSEABLE;
        }
    }

    /** Whether a stored payload still carries anything the redaction would remove. */
    static boolean needsRedaction(String rawJson) {
        return rawJson != null && PII_KEYS.stream().anyMatch(key -> rawJson.contains("\"" + key + "\""));
    }

    private static void strip(JsonNode node) {
        if (node instanceof ObjectNode object) {
            PII_KEYS.forEach(object::remove);
        }
        node.forEach(RawResponseRedaction::strip);
    }
}
