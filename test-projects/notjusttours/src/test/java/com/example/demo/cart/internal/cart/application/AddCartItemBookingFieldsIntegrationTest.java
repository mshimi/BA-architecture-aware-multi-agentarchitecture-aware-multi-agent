package com.example.demo.cart.internal.cart.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.cart.BookingFields;
import com.example.demo.cart.BookingFields.AnswerInput;
import com.example.demo.cart.internal.cart.domain.ExcursionCartItem;
import com.example.demo.cart.internal.shared.OwnerType;
import com.example.demo.cart.internal.cart.web.CartViewAssembler;
import com.example.demo.cart.internal.cart.web.views.CartView;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.application.usecases.excursion.classification.SetBookingFieldAmendmentUseCase;
import com.example.demo.catalog.internal.domain.excursion.classification.BookingFieldAmendment;
import com.example.demo.catalog.internal.domain.excursion.classification.ExcursionRefAssignments.BookingFieldAssignment;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.excursionref.BookingFieldType;
import com.example.demo.shared.domain.money.Currency;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

/**
 * Booking fields on the excursion cart item: frozen at add-to-cart with empty answer slots (per scope + participant
 * count), filled through {@link FillBookingFieldsUseCase}, with per-field + item-level state — surfaced in the
 * {@link CartView} and persisted through the {@code booking_fields} jsonb column.
 */
class AddCartItemBookingFieldsIntegrationTest extends CartPricingFixtures {

    @Autowired
    FillBookingFieldsUseCase fillBookingFields;

    @Autowired
    GetCartUseCase getCart;

    @Autowired
    CartViewAssembler cartViewAssembler;

    @Autowired
    SetBookingFieldAmendmentUseCase setAmendment;

    /** Seed a bookable SHARED excursion with a per-booking name, a per-participant passport, and an optional email. */
    private record Seed(String slug, UUID excursionId, UUID nameField, UUID passportField, UUID emailField) {
    }

    private Seed seedWithFields(String title) {
        return seedWithFields(title, null);
    }

    /**
     * As above, optionally setting the amendment rule <strong>before</strong> the excursion goes live: a
     * classification edit re-checks publish readiness, and this fixture excursion has no media, so editing it
     * after {@code makeLive} would auto-unpublish it (the aggregate's "a live excursion stays publishable" rule).
     */
    private Seed seedWithFields(String title, BookingFieldAmendment amendment) {
        UUID id = seedExcursion(title, ExcursionType.SHARED, TransferRequirement.OPTIONAL, null);
        openDailySchedule(id);
        adultRule(id, "50.00");
        attachCancellation(id);
        UUID name = seedBookingField("Lead traveller name " + title, BookingFieldType.TEXT, List.of());
        UUID passport = seedBookingField("Passport number " + title, BookingFieldType.TEXT, List.of());
        UUID email = seedBookingField("Contact email " + title, BookingFieldType.EMAIL, List.of());
        assignBookingFields(id, List.of(
                new BookingFieldAssignment(name, true, BookingFieldAssignment.Scope.PER_BOOKING, 0),
                new BookingFieldAssignment(passport, true, BookingFieldAssignment.Scope.PER_PARTICIPANT, 1),
                new BookingFieldAssignment(email, false, BookingFieldAssignment.Scope.PER_BOOKING, 2)));
        if (amendment != null) {
            setAmendment.execute(new SetBookingFieldAmendmentUseCase.Command(id, null, amendment));
            // Like the other classification edits in these fixtures: the readiness re-check demotes this
            // media-less excursion, and pricing refuses an unpublished one.
            republishIfDemoted(id);
            em.flush();
        }
        makeLive(id); // the cart view only surfaces an item whose excursion is currently live
        return new Seed(slug(title), id, name, passport, email);
    }

    private static BookingFields.Field byId(BookingFields fields, UUID id) {
        return fields.fields().stream().filter(f -> f.fieldId().equals(id)).findFirst().orElseThrow();
    }

    @Test
    @Transactional
    void addToCartFreezesTheFieldsWithEmptyAnswerSlots() {
        Seed seed = seedWithFields("BF Freeze");

        // 2 adults + 1 child = 3 participants.
        ExcursionCartItem item = addAndLoadItem(command(seed.slug(), null, 2, List.of(8)));
        BookingFields fields = item.getBookingFields();

        assertThat(fields.fields()).hasSize(3);
        // PER_BOOKING fields get one slot (index null); the PER_PARTICIPANT passport gets one per participant.
        assertThat(byId(fields, seed.nameField()).answers()).hasSize(1);
        assertThat(byId(fields, seed.passportField()).answers()).hasSize(3);
        assertThat(byId(fields, seed.passportField()).scope()).isEqualTo(BookingFields.Scope.PER_PARTICIPANT);
        // Nothing filled yet; required fields are invalid, the optional email is valid-but-empty.
        assertThat(byId(fields, seed.nameField()).filled()).isFalse();
        assertThat(byId(fields, seed.nameField()).valid()).isFalse();
        assertThat(byId(fields, seed.emailField()).required()).isFalse();
        assertThat(byId(fields, seed.emailField()).valid()).isTrue();
        assertThat(fields.complete()).isFalse();
        assertThat(item.getBookingFieldsComplete()).isFalse();
    }

    @Test
    @Transactional
    void fillingEveryRequiredFieldCompletesTheItem() {
        Seed seed = seedWithFields("BF Complete");
        UUID user = UUID.randomUUID();
        UUID itemId = addAndLoadItem(command(user, OwnerType.GUEST, seed.slug(), DEPARTURE, SLOT, null, 2, List.of(8)))
                .id();

        fillBookingFields.execute(new FillBookingFieldsUseCase.Command(user, OwnerType.GUEST, itemId, List.of(
                new AnswerInput(seed.nameField(), null, "Jane Doe"),
                new AnswerInput(seed.passportField(), 0, "A1"),
                new AnswerInput(seed.passportField(), 1, "A2"),
                new AnswerInput(seed.passportField(), 2, "A3"))));

        em.flush();
        em.clear(); // round-trip through the jsonb column
        ExcursionCartItem reloaded = em.find(ExcursionCartItem.class, itemId);
        assertThat(byId(reloaded.getBookingFields(), seed.passportField()).filled()).isTrue();
        assertThat(reloaded.getBookingFields().complete()).isTrue();
        assertThat(reloaded.getBookingFieldsComplete()).isTrue();
    }

    @Test
    @Transactional
    void anInvalidEmailKeepsTheItemIncompleteUntilCorrected() {
        Seed seed = seedWithFields("BF Email");
        UUID user = UUID.randomUUID();
        UUID itemId = addAndLoadItem(command(user, OwnerType.GUEST, seed.slug(), DEPARTURE, SLOT, null, 1, List.of()))
                .id();

        // Fill the required fields, but give the (optional) email a malformed value.
        fillBookingFields.execute(new FillBookingFieldsUseCase.Command(user, OwnerType.GUEST, itemId, List.of(
                new AnswerInput(seed.nameField(), null, "Solo"),
                new AnswerInput(seed.passportField(), 0, "P1"),
                new AnswerInput(seed.emailField(), null, "not-an-email"))));
        em.flush();
        em.clear();
        ExcursionCartItem afterBad = em.find(ExcursionCartItem.class, itemId);
        assertThat(byId(afterBad.getBookingFields(), seed.emailField()).valid()).isFalse();
        assertThat(afterBad.getBookingFields().complete()).isFalse();

        // Correcting the email makes the item complete.
        fillBookingFields.execute(new FillBookingFieldsUseCase.Command(user, OwnerType.GUEST, itemId,
                List.of(new AnswerInput(seed.emailField(), null, "solo@example.com"))));
        em.flush();
        em.clear();
        assertThat(em.find(ExcursionCartItem.class, itemId).getBookingFields().complete()).isTrue();
    }

    @Test
    @Transactional
    void cartViewSurfacesPerFieldAndItemState() {
        Seed seed = seedWithFields("BF View");
        UUID user = UUID.randomUUID();
        addAndLoadItem(command(user, OwnerType.GUEST, seed.slug(), DEPARTURE, SLOT, null, 1, List.of()));

        CartView view = cartViewAssembler.assemble(getCart.execute(user, OwnerType.GUEST), Currency.EUR);

        CartView.BookingFieldsView bookingFields =
                ((CartView.ExcursionItemView) view.items().get(0)).bookingFields();
        assertThat(bookingFields).isNotNull();
        assertThat(bookingFields.complete()).isFalse();
        assertThat(bookingFields.fields()).hasSize(3);

        CartView.FieldView passport = bookingFields.fields().stream()
                .filter(field -> field.fieldId().equals(seed.passportField()))
                .findFirst().orElseThrow();
        assertThat(passport.scope()).isEqualTo(BookingFields.Scope.PER_PARTICIPANT);
        assertThat(passport.required()).isTrue();
        assertThat(passport.answers()).hasSize(1); // 1 participant → 1 slot
        assertThat(passport.filled()).isFalse();
        assertThat(passport.valid()).isFalse();

        // The amendment policy the item froze — what checkout warns on ("these cannot be changed after
        // booking"). The seeded excursion never chose one, so it carries the platform default: amendable.
        assertThat(bookingFields.amendable()).isTrue();
    }

    @Test
    @Transactional
    void cartViewCarriesTheAmendmentPolicyTheItemFroze() {
        Seed seed = seedWithFields("BF Amendment",
                new BookingFieldAmendment(BookingFieldAmendment.Policy.DENIED, 48));
        UUID user = UUID.randomUUID();
        addAndLoadItem(command(user, OwnerType.GUEST, seed.slug(), DEPARTURE, SLOT, null, 1, List.of()));

        CartView view = cartViewAssembler.assemble(getCart.execute(user, OwnerType.GUEST), Currency.EUR);
        CartView.BookingFieldsView bookingFields =
                ((CartView.ExcursionItemView) view.items().get(0)).bookingFields();

        // Only the policy travels here — the cut-off belongs to the booking, where there is a trip to count
        // down to. False is what the storefront turns into "these answers cannot be changed after booking".
        assertThat(bookingFields.amendable()).isFalse();
    }

    @Test
    @Transactional
    void fillManyCompletesSeveralItemsInOneCall() {
        Seed a = seedWithFields("BF Batch A");
        Seed b = seedWithFields("BF Batch B");
        UUID user = UUID.randomUUID();
        UUID itemA = addAndLoadItem(command(user, OwnerType.GUEST, a.slug(), DEPARTURE, SLOT, null, 1, List.of())).id();
        UUID itemB = addAndLoadItem(command(user, OwnerType.GUEST, b.slug(), DEPARTURE, SLOT, null, 1, List.of())).id();

        fillBookingFields.fillMany(new FillBookingFieldsUseCase.BatchCommand(user, OwnerType.GUEST, List.of(
                new FillBookingFieldsUseCase.ItemAnswers(itemA, List.of(
                        new AnswerInput(a.nameField(), null, "A name"),
                        new AnswerInput(a.passportField(), 0, "AP1"))),
                new FillBookingFieldsUseCase.ItemAnswers(itemB, List.of(
                        new AnswerInput(b.nameField(), null, "B name"),
                        new AnswerInput(b.passportField(), 0, "BP1"))))));

        em.flush();
        em.clear();
        assertThat(em.find(ExcursionCartItem.class, itemA).getBookingFieldsComplete()).isTrue();
        assertThat(em.find(ExcursionCartItem.class, itemB).getBookingFieldsComplete()).isTrue();
    }

    @Test
    @Transactional
    void aBatchWithAnUnknownItemFailsWithoutMutatingAnything() {
        Seed a = seedWithFields("BF Batch Fail");
        UUID user = UUID.randomUUID();
        UUID itemA = addAndLoadItem(command(user, OwnerType.GUEST, a.slug(), DEPARTURE, SLOT, null, 1, List.of())).id();

        var result = fillBookingFields.fillMany(new FillBookingFieldsUseCase.BatchCommand(user, OwnerType.GUEST, List.of(
                new FillBookingFieldsUseCase.ItemAnswers(itemA, List.of(new AnswerInput(a.nameField(), null, "A name"))),
                new FillBookingFieldsUseCase.ItemAnswers(UUID.randomUUID(), List.of())))); // unknown item

        assertThat(result.isSuccess()).isFalse();
        // All-or-nothing: itemA's name answer must NOT have been applied.
        em.flush();
        em.clear();
        ExcursionCartItem reloaded = em.find(ExcursionCartItem.class, itemA);
        assertThat(byId(reloaded.getBookingFields(), a.nameField()).filled()).isFalse();
    }
}
