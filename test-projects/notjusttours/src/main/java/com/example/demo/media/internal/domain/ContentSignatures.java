package com.example.demo.media.internal.domain;

import com.example.demo.media.MediaType;

/**
 * Checks that bytes are what they were declared to be, by their format's magic number.
 *
 * <p>Until now the content type on an upload was simply believed — it is whatever the browser attached, and the
 * allowlist checked the label rather than the file. That was survivable while every upload arrived through this
 * application, which at least decoded images and rejected the ones that were not images. It stops being survivable
 * once a client PUTs bytes straight into storage: nothing has looked at them, and the object would be published
 * under a content type of the uploader's choosing. Serving attacker-controlled bytes as {@code image/jpeg} from
 * your own domain is how a file host becomes someone else's malware host.
 *
 * <p>Only the leading bytes are read, which is enough to tell a real JPEG from a renamed archive. It is not a virus
 * scanner and does not pretend to be one — it establishes that the container is the format claimed, so the object's
 * declared type is not a lie.
 */
public final class ContentSignatures {

    /** Enough for every signature below; MP4's {@code ftyp} brand sits at offset 4. */
    public static final int PROBE_BYTES = 16;

    private ContentSignatures() {
    }

    /**
     * Whether {@code head} — the first bytes of the object — really is {@code declaredMime}.
     *
     * <p>An unrecognised mime returns false rather than passing: this is only ever called with types that already
     * survived the upload allowlist, so an unknown one here means the two lists have drifted apart, and failing
     * closed is the safe direction for that.
     */
    public static boolean matches(String declaredMime, byte[] head) {
        if (declaredMime == null || head == null) {
            return false;
        }
        return switch (declaredMime) {
            case "image/jpeg" -> startsWith(head, 0xFF, 0xD8, 0xFF);
            case "image/png" -> startsWith(head, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A);
            case "image/gif" -> ascii(head, 0, "GIF87a") || ascii(head, 0, "GIF89a");
            case "application/pdf" -> ascii(head, 0, "%PDF-");
            // OOXML (xlsx/docx) is a ZIP container — a family check, deliberately not per-format: the
            // leading bytes cannot tell a spreadsheet from a document, same as 'ftyp' for mp4/mov below.
            case "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                 "application/vnd.openxmlformats-officedocument.wordprocessingml.document" ->
                    startsWith(head, 0x50, 0x4B, 0x03, 0x04);
            // Legacy Office (xls/doc): the OLE2 compound-file signature.
            case "application/vnd.ms-excel", "application/msword" ->
                    startsWith(head, 0xD0, 0xCF, 0x11, 0xE0, 0xA1, 0xB1, 0x1A, 0xE1);
            // ISO base media (MP4 / QuickTime): a size field, then the 'ftyp' box type at offset 4.
            case "video/mp4", "video/quicktime" -> ascii(head, 4, "ftyp");
            // Matroska/WebM's EBML header.
            case "video/webm" -> startsWith(head, 0x1A, 0x45, 0xDF, 0xA3);
            default -> false;
        };
    }

    /** The media kind {@code declaredMime} belongs to, for checking it against what the caller asked to upload. */
    public static MediaType kindOf(String declaredMime) {
        if (declaredMime == null) {
            return null;
        }
        if (declaredMime.startsWith("image/")) {
            return MediaType.IMAGE;
        }
        if (declaredMime.startsWith("video/")) {
            return MediaType.VIDEO;
        }
        return MediaType.FILE;
    }

    private static boolean startsWith(byte[] head, int... expected) {
        if (head.length < expected.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            if ((head[i] & 0xFF) != expected[i]) {
                return false;
            }
        }
        return true;
    }

    private static boolean ascii(byte[] head, int offset, String expected) {
        if (head.length < offset + expected.length()) {
            return false;
        }
        for (int i = 0; i < expected.length(); i++) {
            if ((head[offset + i] & 0xFF) != expected.charAt(i)) {
                return false;
            }
        }
        return true;
    }
}
