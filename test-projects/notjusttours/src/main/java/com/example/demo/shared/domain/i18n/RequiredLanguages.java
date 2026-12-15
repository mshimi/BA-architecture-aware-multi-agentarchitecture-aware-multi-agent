package com.example.demo.shared.domain.i18n;

import static java.lang.annotation.ElementType.ANNOTATION_TYPE;
import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.ElementType.METHOD;
import static java.lang.annotation.ElementType.PARAMETER;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import com.example.demo.language.Language;
import com.example.demo.language.LanguageQueries;
import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Validates that a {@link Translated} value carries a translation for every <em>required</em> language.
 *
 * <p>The required set is resolved dynamically: when {@link #value()} is left empty, it is taken from the
 * {@code language} module at validation time — the languages enabled for the chosen {@link #scope()} —
 * so the rule follows the platform's live configuration. List specific languages in {@link #value()} to
 * pin them instead. When the language module is unavailable (e.g. an isolated unit test), it falls back
 * to requiring {@link Language#ENGLISH} (the guaranteed fallback of {@link Translated#get}).
 *
 * <p>A {@code null} {@code Translated} is treated as valid — combine with {@code @NotNull} when the
 * field itself is mandatory.
 *
 * <pre>{@code
 * public record CreateExcursion(
 *         @NotNull @RequiredLanguages Translated<String> title,        // every web language required
 *         @RequiredLanguages({Language.ENGLISH}) Translated<String> note) { }
 * }</pre>
 */
@Documented
@Constraint(validatedBy = RequiredLanguages.Validator.class)
@Target({FIELD, METHOD, PARAMETER, ANNOTATION_TYPE})
@Retention(RUNTIME)
public @interface RequiredLanguages {

    /** Explicit required languages; empty (default) ⇒ resolve dynamically from {@link #scope()}. */
    Language[] value() default {};

    /** Which activation defines "required" when {@link #value()} is empty. */
    LanguageScope scope() default LanguageScope.WEB;

    /** Whether a present-but-blank text translation counts as supplied (default: it does not). */
    boolean allowBlank() default false;

    String message() default "is missing required translations";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    /** Spring-managed so it can consult the {@code language} module for the live required set. */
    class Validator implements ConstraintValidator<RequiredLanguages, Translated<?>> {

        @Autowired(required = false)
        private ObjectProvider<LanguageQueries> languageQueries;

        private Set<Language> pinned;
        private LanguageScope scope;
        private boolean allowBlank;

        @Override
        public void initialize(RequiredLanguages annotation) {
            this.pinned = annotation.value().length == 0
                    ? null
                    : EnumSet.copyOf(Arrays.asList(annotation.value()));
            this.scope = annotation.scope();
            this.allowBlank = annotation.allowBlank();
        }

        @Override
        public boolean isValid(Translated<?> value, ConstraintValidatorContext context) {
            if (value == null) {
                return true;
            }
            Set<Language> required = pinned != null
                    ? pinned
                    : LanguageSets.active(languageQueries, scope).orElseGet(() -> EnumSet.of(Language.ENGLISH));

            Map<Language, ?> translations = value.raw();
            Set<Language> missing = required.stream()
                    .filter(lang -> !isSupplied(translations, lang))
                    .collect(Collectors.toCollection(() -> EnumSet.noneOf(Language.class)));

            if (missing.isEmpty()) {
                return true;
            }
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(
                    "missing required translation(s) for: " + codes(missing)).addConstraintViolation();
            return false;
        }

        private boolean isSupplied(Map<Language, ?> translations, Language lang) {
            Object v = translations.get(lang);
            if (v == null) {
                return false;
            }
            return allowBlank || !(v instanceof CharSequence cs) || !cs.toString().isBlank();
        }

        private static String codes(Set<Language> languages) {
            return languages.stream().map(Language::code).collect(Collectors.joining(", "));
        }
    }
}
