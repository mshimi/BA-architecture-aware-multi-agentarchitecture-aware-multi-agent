package com.example.demo.fulfilment.internal.queries.voucher;

import com.example.demo.language.Language;

/**
 * {@link VoucherLabels} bound to one language, so the document builder never carries a {@code Language} around.
 *
 * <p>Placeholders are {@code {0}}, {@code {1}} … substituted literally. Deliberately <strong>not</strong>
 * {@link java.text.MessageFormat}: it treats the apostrophe as an escape character, so French {@code d'un} and
 * Italian {@code l'escursione} would silently swallow the rest of the string — a bug visible only to readers of
 * those languages. The same reasoning is why {@code email}'s template copy does its own substitution.
 */
public final class VoucherCopy {

    private final Language language;

    VoucherCopy(Language language) {
        this.language = language == null ? Language.ENGLISH : language;
    }

    /** The language this copy speaks — the document builder needs it for dates, numbers and {@code Translated}. */
    public Language language() {
        return language;
    }

    /** The label for {@code key}, falling back to English when a translation is missing. */
    public String t(VoucherLabels.Key key) {
        return VoucherLabels.text(key, language);
    }

    /** The label for {@code key} with {@code {0}}, {@code {1}} … replaced by {@code args}, in order. */
    public String t(VoucherLabels.Key key, Object... args) {
        String text = t(key);
        if (args == null || args.length == 0) {
            return text;
        }
        StringBuilder out = new StringBuilder(text.length() + 16 * args.length);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            int close = c == '{' ? text.indexOf('}', i) : -1;
            if (close < 0) {
                out.append(c);
                continue;
            }
            int index = indexBetween(text, i + 1, close);
            if (index < 0 || index >= args.length) {
                out.append(c);   // not a placeholder we can fill — leave it exactly as written
                continue;
            }
            out.append(args[index] == null ? "" : args[index].toString());
            i = close;
        }
        return out.toString();
    }

    /** The digits between {@code from} (inclusive) and {@code to} (exclusive), or -1 if that is not a number. */
    private static int indexBetween(String text, int from, int to) {
        if (to <= from) {
            return -1;
        }
        int value = 0;
        for (int i = from; i < to; i++) {
            char c = text.charAt(i);
            if (c < '0' || c > '9') {
                return -1;
            }
            value = value * 10 + (c - '0');
        }
        return value;
    }
}
