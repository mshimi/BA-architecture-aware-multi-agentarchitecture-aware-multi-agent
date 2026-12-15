package com.example.demo.fulfilment.internal.domain.service;

import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The questions a trip or ride asked at checkout and what the customer answered — both frozen as they were at
 * sale. A supplier who adds a question later has not made this booking incomplete; one who deletes a question
 * has not erased the answer given.
 *
 * <p>The {@link AmendmentRule} lives here, not in the snapshot, because it governs exactly these answers.
 *
 * <p>A record because the whole document is stored as JSONB.
 */
public record BookingFields(

        /** Whether the answers may still be changed, and until when. */
        AmendmentRule amendmentRule,

        /** The questions, in the order they were asked, each with its answers. */
        List<Field> fields) {

    public BookingFields {
        fields = fields == null ? List.of() : List.copyOf(fields);
    }

    /** The frozen rule for changing these answers — {@code null} where none was recorded. */
    public AmendmentRule rule() {
        return amendmentRule;
    }

    /**
     * Replace one traveller's answer to one question, leaving the rest of the frozen document alone.
     *
     * <p>One answer at a time rather than the whole form: the wholesale version — validate every question,
     * collect every problem, replace the lot — belonged to a customer amendment screen that no longer exists,
     * and it took a hundred lines of validation with it. What an operator actually does is fix one wrong
     * surname, and rebuilding the form to do that is how a typo in a slot index erases a passport number.
     *
     * <p>Empty when the question is not one that was asked, or the slot is not one the field has. The caller
     * raises its own exception; this record does not know whose.
     *
     * <p>Applies no timing rule: whether the window is still open is {@link AmendmentRule#allowsChangeAt}, and
     * it depends on WHO is asking, which this document has no way to know.
     */
    public java.util.Optional<BookingFields> answer(String code, int participantIndex, String value) {
        boolean known = fields.stream().anyMatch(f -> f.code().equals(code));
        if (!known || participantIndex < 0) {
            return java.util.Optional.empty();
        }
        List<Field> updated = fields.stream()
                .map(f -> f.code().equals(code) ? f.withAnswer(participantIndex, value) : f)
                .toList();
        return java.util.Optional.of(new BookingFields(amendmentRule, updated));
    }

    public static BookingFields of(AmendmentRule amendmentRule, List<Field> fields) {
        return new BookingFields(amendmentRule, fields);
    }

    /** Whether the customer may still change their answers, frozen with the questions. */
    public record AmendmentRule(Policy policy, Integer hoursBeforeStart) {

        public static AmendmentRule of(Policy policy, Integer hoursBeforeStart) {
            return new AmendmentRule(policy, hoursBeforeStart);
        }

        /**
         * Whether the customer may still change an answer at {@code now}, given when the service starts.
         *
         * <p>Two conditions, and both must hold: the frozen policy said changes were allowed at all, and the
         * cut-off has not been reached. {@code hoursBeforeStart} of {@code null} means the window runs right
         * up to the start.
         *
         * <p><strong>Refuses when anything is unknown.</strong> No rule, no service moment — either way the
         * answer is no. The alternative is granting a change on missing data, and the whole point of freezing
         * the rule at sale is that what the customer was promised is what is enforced. A booking with no
         * knowable start has no window to be inside.
         *
         * <p>Takes the moment rather than reading it, because a rule frozen onto a document cannot know
         * whether it hangs off a trip's departure or a ride's collection time.
         */
        public boolean allowsChangeAt(java.time.LocalDateTime now, java.time.LocalDateTime serviceMoment) {
            if (policy != Policy.ALLOWED || now == null || serviceMoment == null) {
                return false;
            }
            java.time.LocalDateTime until = hoursBeforeStart == null
                    ? serviceMoment
                    : serviceMoment.minusHours(hoursBeforeStart);
            return now.isBefore(until);
        }

        /** Whether answers may be changed after booking. */
        public enum Policy {
            ALLOWED,
            DENIED
        }
    }

    /** One question, frozen as asked, with what came back. */
    public record Field(

            /** Its stable code — what a supplier manifest keys on. */
            String code,

            /** The question as it was put, per language. */
            Translated<String> label,

            /** What sort of answer it takes. */
            FieldType type,

            /** The choices, for a {@link FieldType#SELECT}; empty otherwise. */
            List<String> options,

            /** Whether the service cannot proceed without an answer. */
            boolean required,

            /** Whether it is asked once, or once per traveller. */
            Scope scope,

            /** What came back — one answer, or one per traveller. */
            List<Answer> answers) {

        public Field {
            options = options == null ? List.of() : List.copyOf(options);
            answers = answers == null ? List.of() : List.copyOf(answers);
        }

        public static Field of(String code, Translated<String> label, FieldType type, List<String> options,
                boolean required, Scope scope, List<Answer> answers) {
            return new Field(code, label, type, options, required, scope, answers);
        }

        /**
         * This question with one traveller's answer replaced — or added, when that slot had none.
         *
         * <p>The question itself never changes; only what came back. That is the whole reason the frozen
         * document is safe to edit: a supplier who rewords a question later has not altered what this customer
         * was asked, and an operator fixing an answer has not altered the question either.
         */
        Field withAnswer(int participantIndex, String value) {
            List<Answer> kept = answers.stream()
                    .filter(a -> a.participantIndex() != participantIndex)
                    .toList();
            List<Answer> updated = new java.util.ArrayList<>(kept);
            if (value != null && !value.isBlank()) {
                updated.add(Answer.of(participantIndex, value.trim()));
            }
            updated.sort(java.util.Comparator.comparingInt(Answer::participantIndex));
            return new Field(code, label, type, options, required, scope, updated);
        }
    }

    /** One answer, and which traveller it belongs to — the slot follows {@link Party} order; {@code 0} for a question asked once. */
    public record Answer(int participantIndex, String value) {

        public static Answer of(int participantIndex, String value) {
            return new Answer(participantIndex, value);
        }
    }

    /** What sort of answer a question takes. */
    public enum FieldType {
        TEXT,
        EMAIL,
        TEL,
        DATE,
        TIME,
        DATETIME,
        SELECT
    }

    /** Whether a question is asked once for the whole service, or once of every traveller. */
    public enum Scope {
        PER_TRIP,
        PER_TRAVELLER
    }
}
