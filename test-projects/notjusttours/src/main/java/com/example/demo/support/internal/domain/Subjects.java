package com.example.demo.support.internal.domain;

/**
 * Pure, code-point-aware helpers for deriving a ticket's auto {@code subject} from the first message and a short
 * {@code excerpt} for event payloads — ported from the Go module for identical UX. Uses code points (not chars) so
 * multi-byte characters / emoji are counted and cut correctly.
 */
public final class Subjects {

    private static final String ELLIPSIS = "…";
    private static final String DEFAULT_SUBJECT = "New conversation";
    private static final int SUBJECT_MAX = 60;
    private static final int SUBJECT_WORD_BOUNDARY_MIN = 40;
    private static final int EXCERPT_MAX = 120;

    /** The maximum length of an admin-edited subject (code points). */
    public static final int MAX_ADMIN_SUBJECT = 200;

    private Subjects() {
    }

    /**
     * The auto subject from a first message: blank → {@value #DEFAULT_SUBJECT}; ≤60 code points → the whole (trimmed)
     * body; else cut at ≤60 code points preferring a whitespace boundary at index ≥40 (so it does not split a word),
     * trailing whitespace stripped, with a {@code …} appended.
     */
    public static String subject(String body) {
        String trimmed = body == null ? "" : body.strip();
        if (trimmed.isEmpty()) {
            return DEFAULT_SUBJECT;
        }
        if (trimmed.codePointCount(0, trimmed.length()) <= SUBJECT_MAX) {
            return trimmed;
        }
        String head = trimmed.substring(0, trimmed.offsetByCodePoints(0, SUBJECT_MAX)); // exactly 60 code points
        int boundary = lastWhitespaceFromCodePoint(head, SUBJECT_WORD_BOUNDARY_MIN);
        if (boundary >= 0) {
            head = head.substring(0, boundary);
        }
        return head.stripTrailing() + ELLIPSIS;
    }

    /** A short preview: ≤120 code points returned as-is (trimmed); else the first 120 code points + {@code …}. */
    public static String excerpt(String body) {
        String trimmed = body == null ? "" : body.strip();
        if (trimmed.codePointCount(0, trimmed.length()) <= EXCERPT_MAX) {
            return trimmed;
        }
        return trimmed.substring(0, trimmed.offsetByCodePoints(0, EXCERPT_MAX)) + ELLIPSIS;
    }

    /** The char index of the last whitespace in {@code s} at or after code-point index {@code minCodePoint}, or -1. */
    private static int lastWhitespaceFromCodePoint(String s, int minCodePoint) {
        int start = s.offsetByCodePoints(0, minCodePoint);
        int found = -1;
        for (int i = start; i < s.length(); i++) {
            if (Character.isWhitespace(s.charAt(i))) {
                found = i;
            }
        }
        return found;
    }
}
