package com.example.demo.cart;

import com.example.demo.shared.domain.i18n.Translated;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

/**
 * The excursion's custom booking fields, frozen onto an {@link ExcursionCartItem} and filled by the customer — a
 * booking-local copy (never the catalog / excursionref types) so the cart stays independent of those modules. Each
 * {@link Field} carries the frozen definition (id, code, {@link FieldType type}, label, options), its per-excursion
 * assignment ({@code required}, {@link Scope scope}, {@code sortOrder}) and the customer's {@link Answer answers}:
 * one for {@link Scope#PER_BOOKING}, one per participant for {@link Scope#PER_PARTICIPANT} (slot 0 = the first adult,
 * … then children, matching {@link Party}).
 *
 * <p>{@link Field#filled()} / {@link Field#valid()} and the item-wide {@link #complete()} are <strong>derived</strong>
 * (not stored) — computed from the answers + frozen definition, so they never go stale. Persisted as JSON.
 *
 * <p>{@link #amendment()} is the rule governing whether these answers may still be changed after booking, frozen
 * alongside them at add-to-cart so the terms shown at checkout are the ones honoured. It rides in the same
 * document, so it reaches the order and the booking with the fields it governs; null on a transfer's set and on
 * any document frozen before the rule existed.
 */
public record BookingFields(List<Field> fields, BookingFieldAmendment amendment) {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern TEL = Pattern.compile("^[+(]?[\\d][\\d ()+\\-]{4,}$");

    public BookingFields {
        fields = fields == null ? List.of() : List.copyOf(fields);
    }

    /**
     * Fields with no amendment rule — a transfer's set (the rule is an excursion concept), and the shape every
     * document frozen before the rule existed reads back as.
     */
    public BookingFields(List<Field> fields) {
        this(fields, null);
    }

    /** True when every field is valid — nothing required is missing and no filled value is invalid (ready to book). */
    public boolean complete() {
        return fields.stream().allMatch(Field::valid);
    }

    /** Apply {@code inputs} to the matching answer slots (by field id + participant index); unmatched slots keep their value. */
    public BookingFields withAnswers(List<AnswerInput> inputs) {
        List<AnswerInput> applied = inputs == null ? List.of() : inputs;
        // The amendment rule was frozen when the item was added; filling answers never renegotiates it.
        return new BookingFields(fields.stream().map(field -> field.withAnswers(applied)).toList(), amendment);
    }

    /**
     * One booking field with the customer's answer(s). {@code type} / {@code code} / {@code label} are {@code null}
     * when the field definition no longer resolves; {@code placeholder} / {@code helpText} are the frozen input
     * hints (nullable); {@code options} is non-empty only for {@link FieldType#SELECT}.
     */
    public record Field(UUID fieldId, String code, FieldType type, Translated<String> label,
            Translated<String> placeholder, Translated<String> helpText, List<String> options,
            boolean required, Scope scope, int sortOrder, List<Answer> answers) {

        public Field {
            Objects.requireNonNull(fieldId, "fieldId must not be null");
            options = options == null ? List.of() : List.copyOf(options);
            answers = answers == null ? List.of() : List.copyOf(answers);
        }

        /**
         * A field with answer slots: one for PER_BOOKING, one per participant for PER_PARTICIPANT. When
         * {@code prefillValue} is non-blank the slot is pre-seeded with it — for PER_PARTICIPANT only the lead
         * traveller (slot 0), since the pre-fill comes from the account holder; the value stays editable and counts
         * as filled. A blank / null {@code prefillValue} leaves every slot empty (guests, or no known datum).
         */
        public static Field empty(UUID fieldId, String code, FieldType type, Translated<String> label,
                Translated<String> placeholder, Translated<String> helpText, List<String> options,
                boolean required, Scope scope, int sortOrder, int participants, String prefillValue) {
            String seed = notBlank(prefillValue) ? prefillValue.trim() : null;
            List<Answer> slots = scope == Scope.PER_PARTICIPANT
                    ? IntStream.range(0, Math.max(participants, 0))
                            .mapToObj(i -> new Answer(i, i == 0 ? seed : null)).toList()
                    : List.of(new Answer(null, seed));
            return new Field(fieldId, code, type, label, placeholder, helpText, options, required, scope, sortOrder,
                    slots);
        }

        /** Every expected answer slot has a non-blank value. */
        public boolean filled() {
            return !answers.isEmpty() && answers.stream().allMatch(answer -> notBlank(answer.value()));
        }

        /** Required ⇒ fully filled, and every non-blank value passes this field's {@link FieldType type} check. */
        public boolean valid() {
            if (required && !filled()) {
                return false;
            }
            return answers.stream().allMatch(answer -> !notBlank(answer.value()) || accepts(answer.value()));
        }

        private boolean accepts(String value) {
            if (type == null) {
                return true; // definition no longer resolves — cannot type-check
            }
            return switch (type) {
                case TEXT -> true;
                case EMAIL -> EMAIL.matcher(value).matches();
                case TEL -> TEL.matcher(value).matches();
                case DATE -> isIsoDate(value);
                case TIME -> isIsoTime(value);
                case DATETIME -> isIsoDateTime(value);
                case SELECT -> options.contains(value);
            };
        }

        private Field withAnswers(List<AnswerInput> inputs) {
            List<Answer> updated = answers.stream()
                    .map(answer -> inputs.stream()
                            .filter(in -> fieldId.equals(in.fieldId())
                                    && Objects.equals(answer.participantIndex(), in.participantIndex()))
                            .reduce((first, second) -> second) // last input wins
                            .map(in -> new Answer(answer.participantIndex(), in.value()))
                            .orElse(answer))
                    .toList();
            return new Field(fieldId, code, type, label, placeholder, helpText, options, required, scope, sortOrder,
                    updated);
        }
    }

    /** One answer. {@code participantIndex} is {@code null} for a PER_BOOKING field, the 0-based slot for PER_PARTICIPANT. */
    public record Answer(Integer participantIndex, String value) {
    }

    /** A value to apply to a field's answer slot — matched by {@code fieldId} + {@code participantIndex}. */
    public record AnswerInput(UUID fieldId, Integer participantIndex, String value) {
    }

    /** The input kind — drives which control the checkout renders and how the value validates. */
    public enum FieldType {
        TEXT,
        EMAIL,
        TEL,
        DATE,
        TIME,
        DATETIME,
        SELECT
    }

    /** Whether the field is collected once per booking or once per participant. */
    public enum Scope {
        PER_BOOKING,
        PER_PARTICIPANT
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    private static boolean isIsoDate(String value) {
        try {
            LocalDate.parse(value);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    private static boolean isIsoTime(String value) {
        try {
            LocalTime.parse(value);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    private static boolean isIsoDateTime(String value) {
        try {
            LocalDateTime.parse(value);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }
}
