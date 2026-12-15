package com.example.demo.shared.domain.i18n;

import static java.lang.annotation.ElementType.ANNOTATION_TYPE;
import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.ElementType.METHOD;
import static java.lang.annotation.ElementType.PARAMETER;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import com.example.demo.language.Language;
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

/**
 * Validates that every text translation in a {@link Translated} has a length within {@code [min, max]}
 * — the i18n analogue of {@code @Size} applied to each language's value. Non-text and {@code null}
 * values are ignored (pair with {@link NoBlankTranslations} to reject empty content).
 *
 * <p>A {@code null} {@code Translated} is treated as valid.
 *
 * <pre>{@code
 * @TranslationLength(max = 120) Translated<String> title;
 * }</pre>
 */
@Documented
@Constraint(validatedBy = TranslationLength.Validator.class)
@Target({FIELD, METHOD, PARAMETER, ANNOTATION_TYPE})
@Retention(RUNTIME)
public @interface TranslationLength {

    /** Minimum length each supplied text translation must have. */
    int min() default 0;

    /** Maximum length each supplied text translation may have. */
    int max() default Integer.MAX_VALUE;

    String message() default "has translations outside the allowed length";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<TranslationLength, Translated<?>> {

        private int min;
        private int max;

        @Override
        public void initialize(TranslationLength annotation) {
            this.min = annotation.min();
            this.max = annotation.max();
        }

        @Override
        public boolean isValid(Translated<?> value, ConstraintValidatorContext context) {
            if (value == null) {
                return true;
            }
            Set<Language> offending = value.raw().entrySet().stream()
                    .filter(e -> e.getValue() instanceof CharSequence cs && (cs.length() < min || cs.length() > max))
                    .map(java.util.Map.Entry::getKey)
                    .collect(Collectors.toCollection(() -> EnumSet.noneOf(Language.class)));

            if (offending.isEmpty()) {
                return true;
            }
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(
                    "translation length must be between " + min + " and " + max + " for: " + codes(offending))
                    .addConstraintViolation();
            return false;
        }

        private static String codes(Set<Language> languages) {
            return languages.stream().map(Language::code).collect(Collectors.joining(", "));
        }
    }
}
