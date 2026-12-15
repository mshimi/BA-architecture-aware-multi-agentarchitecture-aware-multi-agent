package com.example.demo.media.internal.domain;

import java.nio.charset.StandardCharsets;
import java.net.URLEncoder;

/**
 * How a stored object announces whether it should be displayed or saved, and under what name.
 *
 * <p>A delivery rule rather than a transport detail, which is why it lives here: the same string is used two ways
 * and both have to agree. When this application serves the bytes it becomes a response header; when the browser
 * fetches the object directly it has to have been written as object metadata at upload time, because by then there
 * is no response of ours left to add anything to.
 */
public final class ContentDispositions {

    private ContentDispositions() {
    }

    /**
     * {@code attachment} with the original filename when there is one, otherwise nothing.
     *
     * <p>A name is only carried for things meant to be saved. Images and video are displayed in place, and giving
     * them a disposition would only invite a browser to download what the page wanted to render.
     *
     * <p>Both {@code filename} and RFC 5987's {@code filename*} are emitted: the plain form is stripped to ASCII for
     * clients that only understand it, the encoded form carries the real name for everything else — which matters
     * here, where an uploaded document may well be named in Arabic, Cyrillic or German.
     */
    public static String forObject(String mimeType, String downloadFilename) {
        if (downloadFilename == null || downloadFilename.isBlank()) {
            return null;
        }
        String sanitised = sanitise(downloadFilename);
        String ascii = sanitised.replaceAll("[^\\x20-\\x7E]", "_").replace("\"", "'");
        String encoded = URLEncoder.encode(sanitised, StandardCharsets.UTF_8).replace("+", "%20");
        return "attachment; filename=\"" + ascii + "\"; filename*=UTF-8''" + encoded;
    }

    /**
     * Reduce an uploaded name to something safe to put in a header and in a save dialog: no path separators (so it
     * cannot suggest a directory), no control characters (so it cannot break the header), and bounded length.
     */
    public static String sanitise(String filename) {
        String base = filename.replace('\\', '/');
        int slash = base.lastIndexOf('/');
        if (slash >= 0) {
            base = base.substring(slash + 1);
        }
        base = base.replaceAll("[\\p{Cntrl}]", "").trim();
        if (base.isEmpty()) {
            return "download";
        }
        return base.length() > 120 ? base.substring(0, 120) : base;
    }
}
