package com.example.demo.cart;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.cart.BookingFields.Answer;
import com.example.demo.cart.BookingFields.AnswerInput;
import com.example.demo.cart.BookingFields.Field;
import com.example.demo.cart.BookingFields.FieldType;
import com.example.demo.cart.BookingFields.Scope;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The booking-field validation + completeness logic: per-type validity, required/optional, participant slots. */
class BookingFieldsTest {

    private static final UUID FID = UUID.randomUUID();

    /** A PER_BOOKING field with the given values as its single/first answers. */
    private static Field field(FieldType type, boolean required, List<String> options, String value) {
        return new Field(FID, "code", type, null, null, null, options, required, Scope.PER_BOOKING, 0,
                List.of(new Answer(null, value)));
    }

    @Test
    void requiredEmptyFieldIsNeitherFilledNorValid() {
        Field f = field(FieldType.TEXT, true, List.of(), null);
        assertThat(f.filled()).isFalse();
        assertThat(f.valid()).isFalse();
        assertThat(new BookingFields(List.of(f)).complete()).isFalse();
    }

    @Test
    void optionalEmptyFieldIsValidButNotFilled() {
        Field f = field(FieldType.TEXT, false, List.of(), " ");
        assertThat(f.filled()).isFalse();
        assertThat(f.valid()).isTrue();
        assertThat(new BookingFields(List.of(f)).complete()).isTrue();
    }

    @Test
    void filledTextFieldIsValid() {
        Field f = field(FieldType.TEXT, true, List.of(), "John Smith");
        assertThat(f.filled()).isTrue();
        assertThat(f.valid()).isTrue();
    }

    @Test
    void emailIsTypeChecked() {
        assertThat(field(FieldType.EMAIL, true, List.of(), "not-an-email").valid()).isFalse();
        assertThat(field(FieldType.EMAIL, true, List.of(), "traveller@example.com").valid()).isTrue();
    }

    @Test
    void dateIsTypeChecked() {
        assertThat(field(FieldType.DATE, true, List.of(), "2026-08-15").valid()).isTrue();
        assertThat(field(FieldType.DATE, true, List.of(), "15/08/2026").valid()).isFalse();
    }

    @Test
    void telIsTypeChecked() {
        assertThat(field(FieldType.TEL, true, List.of(), "+20 100 1234567").valid()).isTrue();
        assertThat(field(FieldType.TEL, true, List.of(), "call me").valid()).isFalse();
    }

    @Test
    void timeIsTypeChecked() {
        assertThat(field(FieldType.TIME, true, List.of(), "14:30").valid()).isTrue();
        assertThat(field(FieldType.TIME, true, List.of(), "2:30 PM").valid()).isFalse();
    }

    @Test
    void dateTimeIsTypeChecked() {
        assertThat(field(FieldType.DATETIME, true, List.of(), "2026-08-15T14:30").valid()).isTrue();
        assertThat(field(FieldType.DATETIME, true, List.of(), "2026-08-15 14:30").valid()).isFalse();
    }

    @Test
    void selectMustBeOneOfTheOptions() {
        assertThat(field(FieldType.SELECT, true, List.of("S", "M", "L"), "M").valid()).isTrue();
        assertThat(field(FieldType.SELECT, true, List.of("S", "M", "L"), "XL").valid()).isFalse();
    }

    @Test
    void perParticipantFieldNeedsEveryParticipantSlotFilled() {
        Field empty = Field.empty(FID, "passport", FieldType.TEXT, null, null, null, List.of(), true,
                Scope.PER_PARTICIPANT, 0, 3, null);
        assertThat(empty.answers()).hasSize(3);
        assertThat(empty.filled()).isFalse();

        // Fill two of the three participants → still incomplete.
        BookingFields two = new BookingFields(List.of(empty)).withAnswers(List.of(
                new AnswerInput(FID, 0, "A123"), new AnswerInput(FID, 1, "B456")));
        assertThat(two.fields().get(0).filled()).isFalse();
        assertThat(two.complete()).isFalse();

        // Fill the third → complete.
        BookingFields all = two.withAnswers(List.of(new AnswerInput(FID, 2, "C789")));
        assertThat(all.fields().get(0).filled()).isTrue();
        assertThat(all.complete()).isTrue();
    }

    @Test
    void withAnswersOnlyTouchesMatchingSlots() {
        Field empty = Field.empty(FID, "code", FieldType.TEXT, null, null, null, List.of(), false,
                Scope.PER_PARTICIPANT, 0, 2, null);
        BookingFields filled = new BookingFields(List.of(empty)).withAnswers(List.of(
                new AnswerInput(FID, 1, "second"),
                new AnswerInput(UUID.randomUUID(), 0, "other-field"))); // wrong field id → ignored

        List<Answer> answers = filled.fields().get(0).answers();
        assertThat(answers.get(0).value()).isNull();        // slot 0 untouched
        assertThat(answers.get(1).value()).isEqualTo("second");
    }

    @Test
    void prefillSeedsThePerBookingSlotAndCountsAsFilled() {
        Field seeded = Field.empty(FID, "full_name", FieldType.TEXT, null, null, null, List.of(), true,
                Scope.PER_BOOKING, 0, 2, "Jane Traveller");
        assertThat(seeded.answers()).singleElement()
                .satisfies(answer -> assertThat(answer.value()).isEqualTo("Jane Traveller"));
        assertThat(seeded.filled()).isTrue();
        assertThat(seeded.valid()).isTrue();
    }

    @Test
    void prefillSeedsOnlyTheLeadTravellerForPerParticipant() {
        Field seeded = Field.empty(FID, "nationality", FieldType.TEXT, null, null, null, List.of(), true,
                Scope.PER_PARTICIPANT, 0, 3, "EG");
        List<Answer> answers = seeded.answers();
        assertThat(answers).hasSize(3);
        assertThat(answers.get(0).value()).isEqualTo("EG"); // lead traveller only
        assertThat(answers.get(1).value()).isNull();
        assertThat(answers.get(2).value()).isNull();
        assertThat(seeded.filled()).isFalse(); // the other participants still need their own value
    }

    @Test
    void blankPrefillLeavesSlotsEmpty() {
        Field seeded = Field.empty(FID, "phone", FieldType.TEL, null, null, null, List.of(), false,
                Scope.PER_BOOKING, 0, 1, "   ");
        assertThat(seeded.answers().get(0).value()).isNull();
        assertThat(seeded.filled()).isFalse();
    }

    @Test
    void completeRollsUpAcrossFields() {
        Field ok = field(FieldType.TEXT, true, List.of(), "filled");
        Field missing = new Field(UUID.randomUUID(), "c2", FieldType.EMAIL, null, null, null, List.of(), true,
                Scope.PER_BOOKING, 1, List.of(new Answer(null, null)));
        assertThat(new BookingFields(List.of(ok, missing)).complete()).isFalse();

        Field fixed = new Field(missing.fieldId(), "c2", FieldType.EMAIL, null, null, null, List.of(), true,
                Scope.PER_BOOKING, 1, List.of(new Answer(null, "x@y.com")));
        assertThat(new BookingFields(List.of(ok, fixed)).complete()).isTrue();
    }
}
