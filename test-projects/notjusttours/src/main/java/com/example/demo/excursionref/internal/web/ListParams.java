package com.example.demo.excursionref.internal.web;

import java.util.Arrays;
import java.util.Locale;

/**
 * Strict parsing for the {@code ?view=} / {@code ?dir=} list parameters shared by the five admin
 * controllers (W7). These used to be stringly typed with opposite typo fallbacks — on the list any value
 * other than {@code detail} meant summary, on the single fetch any value other than {@code summary} meant
 * detail, so {@code ?view=detials} produced opposite shapes per endpoint. Unknown values are now an
 * {@link IllegalArgumentException} → the shared advice's 400, while the documented (case-insensitive)
 * values keep working. Plain parsing instead of enum {@code @RequestParam} binding because Spring MVC's
 * String→enum conversion is case-sensitive and the public contract is lowercase.
 */
final class ListParams {

    enum View { SUMMARY, DETAIL }

    enum Dir { ASC, DESC }

    private ListParams() {
    }

    /** True when {@code dir} is {@code desc}; unknown values are a 400, not a silent {@code asc}. */
    static boolean desc(String dir) {
        return parse(Dir.class, dir, "dir") == Dir.DESC;
    }

    /** True when {@code view} is {@code detail}; unknown values are a 400. */
    static boolean detailed(String view) {
        return parse(View.class, view, "view") == View.DETAIL;
    }

    /** True when {@code view} is {@code summary}; unknown values are a 400. */
    static boolean summary(String view) {
        return parse(View.class, view, "view") == View.SUMMARY;
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String raw, String param) {
        try {
            return Enum.valueOf(type, raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            throw new IllegalArgumentException(param + " must be one of "
                    + Arrays.toString(type.getEnumConstants()).toLowerCase(Locale.ROOT) + " (got '" + raw + "')");
        }
    }
}
