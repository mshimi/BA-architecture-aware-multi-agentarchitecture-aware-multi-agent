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
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Validates that a {@link Translated} only carries translations for <em>existing</em> languages — those
 * currently enabled for the chosen {@link #scope()}. Stops a caller from submitting a translation in a
 * language the platform does not (or no longer) supports.
 *
 * <p>Resolved dynamically against the {@code language} module at validation time. When that module is
 * unavailable (e.g. an isolated unit test), it falls back to accepting any known {@link Language}
 * constant.
 *
 * <p>A {@code null} {@code Translated} is treated as valid.
 */
@Documented
@Constraint(validatedBy = SupportedLanguages.Validator.class)
@Target({FIELD, METHOD, PARAMETER, ANNOTATION_TYPE})
@Retention(RUNTIME)
public @interface SupportedLanguages {

    /** Which activation defines the set of acceptable languages. */
    LanguageScope scope() default LanguageScope.ANY;

    String message() default "contains translations for unsupported languages";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    /** Spring-managed so it can consult the {@code language} module for the live supported set. */
    class Validator implements ConstraintValidator<SupportedLanguages, Translated<?>> {

        @Autowired(required = false)
        private ObjectProvider<LanguageQueries> languageQueries;

        private LanguageScope scope;

        @Override
        public void initialize(SupportedLanguages annotation) {
            this.scope = annotation.scope();
        }

        @Override
        public boolean isValid(Translated<?> value, ConstraintValidatorContext context) {
            if (value == null) {
                return true;
            }
            Set<Language> supported = LanguageSets.active(languageQueries, scope)
                    .orElseGet(() -> EnumSet.allOf(Language.class)); // no language module → any known language

            Set<Language> unsupported = value.raw().keySet().stream()
                    .filter(lang -> !supported.contains(lang))
                    .collect(Collectors.toCollection(() -> EnumSet.noneOf(Language.class)));

            if (unsupported.isEmpty()) {
                return true;
            }
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(
                    "unsupported language(s): " + codes(unsupported)).addConstraintViolation();
            return false;
        }

        private static String codes(Set<Language> languages) {
            return languages.stream().map(Language::code).collect(Collectors.joining(", "));
        }
    }
}
