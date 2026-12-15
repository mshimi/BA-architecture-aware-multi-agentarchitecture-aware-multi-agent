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
 * Validates that a {@link Translated} has no {@code null} or blank text values — every supplied
 * translation must carry actual content. Non-text values (a {@code Translated} of something other than
 * a {@link CharSequence}) are only checked for {@code null}.
 *
 * <p>Does not require any particular language to be present (use {@link RequiredLanguages} for that); it
 * only rejects empty content for the languages that <em>are</em> supplied. A {@code null}
 * {@code Translated} is treated as valid.
 */
@Documented
@Constraint(validatedBy = NoBlankTranslations.Validator.class)
@Target({FIELD, METHOD, PARAMETER, ANNOTATION_TYPE})
@Retention(RUNTIME)
public @interface NoBlankTranslations {

    String message() default "must not contain blank translations";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<NoBlankTranslations, Translated<?>> {

        @Override
        public boolean isValid(Translated<?> value, ConstraintValidatorContext context) {
            if (value == null) {
                return true;
            }
            Set<Language> blank = value.raw().entrySet().stream()
                    .filter(e -> isBlank(e.getValue()))
                    .map(java.util.Map.Entry::getKey)
                    .collect(Collectors.toCollection(() -> EnumSet.noneOf(Language.class)));

            if (blank.isEmpty()) {
                return true;
            }
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(
                    "blank translation(s) for: " + codes(blank)).addConstraintViolation();
            return false;
        }

        private static boolean isBlank(Object value) {
            return value == null || (value instanceof CharSequence cs && cs.toString().isBlank());
        }

        private static String codes(Set<Language> languages) {
            return languages.stream().map(Language::code).collect(Collectors.joining(", "));
        }
    }
}
