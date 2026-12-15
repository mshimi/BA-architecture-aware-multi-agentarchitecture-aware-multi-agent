package com.example.demo.email.domain.template;

import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.Arrays;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * One template's words: a subject and a body, each translated. The unit an admin edits and the unit a default
 * ships as — the same shape either way, so the fallback and the override are interchangeable at the point of
 * rendering.
 *
 * @param subject one line, per language
 * @param body    the message, per language
 */
public record TemplateCopy(Translated<String> subject, Translated<String> body) {

    /** {@code {name}} — the same placeholder syntax the storefront's own i18n catalogues use. */
    static final Pattern PLACEHOLDER = Pattern.compile("\\{([a-zA-Z][a-zA-Z0-9]*)}");

    public TemplateCopy {
        if (subject == null || body == null) {
            throw new IllegalArgumentException("a template needs both a subject and a body");
        }
    }

    /** The subject for {@code language}, falling back to English (see {@link Translated#get}). */
    public String subjectIn(Language language) {
        return subject.get(language);
    }

    /** The body for {@code language}, falling back to English. */
    public String bodyIn(Language language) {
        return body.get(language);
    }

    /**
     * Every placeholder used anywhere in this copy, in any language — what save-time validation checks against
     * the kind's declared variables. Across ALL languages on purpose: a translation that invents
     * {@code {kundenName}} is exactly as broken as an English one that does, and only the reader of that one
     * language would ever see it.
     */
    public Set<String> placeholdersUsed() {
        return java.util.stream.Stream.concat(
                        Arrays.stream(Language.values()).map(subject::getExact).flatMap(java.util.Optional::stream),
                        Arrays.stream(Language.values()).map(body::getExact).flatMap(java.util.Optional::stream))
                .flatMap(text -> PLACEHOLDER.matcher(text).results().map(result -> result.group(1)))
                .collect(Collectors.toUnmodifiableSet());
    }

    /** Whether any language is missing — the admin editor's "still to translate" list. */
    public Set<Language> missingLanguages() {
        return Arrays.stream(Language.values())
                .filter(language -> subject.getExact(language).isEmpty() || body.getExact(language).isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    /** Replaces {@code {name}} with {@code model}'s value; an unknown name is left alone for the caller to catch. */
    public static String fill(String text, java.util.Map<String, String> model) {
        Matcher matcher = PLACEHOLDER.matcher(text);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String value = model.get(matcher.group(1));
            matcher.appendReplacement(out, Matcher.quoteReplacement(value == null ? matcher.group() : value));
        }
        matcher.appendTail(out);
        return out.toString();
    }
}
