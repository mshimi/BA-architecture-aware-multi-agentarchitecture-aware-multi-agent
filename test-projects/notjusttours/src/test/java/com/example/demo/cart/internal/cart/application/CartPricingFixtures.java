package com.example.demo.cart.internal.cart.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.cart.internal.cart.domain.CartException;
import com.example.demo.cart.ExcursionBreakdown;
import com.example.demo.cart.internal.cart.domain.ExcursionCartItem;
import com.example.demo.cart.MarkedUpPrice;
import com.example.demo.cart.internal.shared.OwnerType;
import com.example.demo.catalog.internal.application.usecases.commercial.offer.LaunchOfferUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.pricing.IntroducePriceRuleUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.schedule.OpenScheduleUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.classification.SetBookingFieldsUseCase;
import com.example.demo.catalog.internal.domain.commercials.offer.OfferInput;
import com.example.demo.catalog.internal.domain.commercials.offer.OfferKind;
import com.example.demo.catalog.internal.domain.commercials.pricing.GroupBracketInput;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRuleInput;
import com.example.demo.catalog.internal.domain.commercials.schedule.CapacityKind;
import com.example.demo.catalog.internal.domain.commercials.schedule.PatternKind;
import com.example.demo.catalog.internal.domain.commercials.schedule.ScheduleInput;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationPolicy;
import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationTier;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.catalog.internal.domain.excursion.classification.ExcursionRefAssignments.BookingFieldAssignment;
import com.example.demo.catalog.internal.domain.excursion.transfer.PickupTimeWindow;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferEdit;
import com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.domain.live.FromPrice;
import com.example.demo.catalog.internal.domain.live.LiveExcursion;
import com.example.demo.catalog.internal.domain.live.LiveExcursionRepository;
import com.example.demo.catalog.internal.domain.live.SocialProof;
import com.example.demo.catalog.internal.queries.ExcursionQueries;
import com.example.demo.catalog.internal.queries.views.ExcursionRow;
import com.example.demo.excursionref.BookingFieldType;
import com.example.demo.excursionref.BookingFieldUseCase;
import com.example.demo.excursionref.PrefillSource;
import com.example.demo.geography.AreaUseCase;
import com.example.demo.geography.CityUseCase;
import com.example.demo.geography.Polygon;
import com.example.demo.geography.CountryUseCase;
import com.example.demo.geography.LocationType;
import com.example.demo.geography.LocationUseCase;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Shared harness for the {@code AddCartItemUseCase} integration tests â€” seeds a catalog excursion (schedule, price
 * rule, cancellation policy, optional children policy / transfer area / offer) plus geography (area + hotel), then
 * adds it to the cart and loads the persisted item so the tests can assert its {@link ExcursionBreakdown}.
 *
 * <p>Amounts are EUR. No markup row is seeded, so the platform markup resolves to the deterministic default
 * <strong>50 %</strong> ({@code cost â†’ cost Ã— 1.5}); markup scope resolution is owned by the markup module's own
 * tests. Concrete subclasses add {@code @Test} methods (each {@code @Transactional} so the seed + execute + assert
 * share one rolled-back transaction).
 */
@SpringBootTest
abstract class CartPricingFixtures {

    /** Clears the schedule's default 7-day booking lead. */
    protected static final LocalDate DEPARTURE = LocalDate.now().plusDays(30);
    protected static final String SLOT = "09:00";
    protected static final BigDecimal MARKUP = new BigDecimal("50"); // the default percentage, applied to every line

    @Autowired
    protected EntityManager em;

    @Autowired
    protected ExcursionQueries queries;

    @Autowired
    protected OpenScheduleUseCase openSchedule;

    @Autowired
    protected IntroducePriceRuleUseCase introducePriceRule;

    @Autowired
    protected LaunchOfferUseCase launchOffer;

    @Autowired
    protected BookingFieldUseCase bookingFieldUseCase;

    @Autowired
    protected SetBookingFieldsUseCase setBookingFields;

    @Autowired
    protected CountryUseCase countryUseCase;

    @Autowired
    protected CityUseCase cityUseCase;

    @Autowired
    protected AreaUseCase areaUseCase;

    @Autowired
    protected LocationUseCase locationUseCase;

    @Autowired
    protected AddCartItemUseCase addCartItem;

    @Autowired
    protected LiveExcursionRepository liveExcursions;

    // --- catalog seeding -------------------------------------------------------------------------------------------

    /** Seed an excursion of {@code type} with the given transfer requirement and optional children policy. */
    protected UUID seedExcursion(String title, ExcursionType type, TransferRequirement requirement,
            ChildrenPolicy childrenPolicy) {
        var builder = Excursion.builder(new Translated<>(Map.of(Language.ENGLISH, title)),
                type, requirement, SupplierInfo.of(UUID.randomUUID()), Currency.EUR);
        if (childrenPolicy != null) {
            builder.childrenPolicies(List.of(childrenPolicy));
        }
        Excursion excursion = builder.build();
        // Published, because these fixtures price into a cart the way a customer would, and quoting now refuses an
        // unpublished excursion (catalog A1). A freshly built one is DRAFT, and publish() accepts only PENDING /
        // UNPUBLISHED, so walk the real lifecycle rather than forcing the state.
        excursion.submitForReview();
        excursion.publish("fixture");
        em.persist(excursion);
        em.flush();
        return queries.bySlug(slug(title)).orElseThrow().id();
    }

    protected static String slug(String title) {
        return title.toLowerCase().replace(' ', '-');
    }

    /** Flip the excursion to ON_REQUEST — bookings must be supplier-confirmed before payment. */
    protected void markOnRequest(UUID excursionId) {
        em.find(Excursion.class, excursionId).setConfirmationMode(ConfirmationMode.ON_REQUEST);
        em.flush();
    }

    /** Open a DAILY schedule with a single 09:00 slot and 20 pooled seats. */
    protected void openDailySchedule(UUID excursionId) {
        openSchedule.execute(new OpenScheduleUseCase.Command(excursionId, new ScheduleInput(
                PatternKind.DAILY, Set.of(), 1, List.of(), null, null,
                List.of(SLOT), CapacityKind.PER_DEPARTURE, 20, null, null)));
    }

    /** A per-person (SHARED) adult price rule effective from the departure date. */
    protected void adultRule(UUID excursionId, String pricePerPerson) {
        introducePriceRule.execute(new IntroducePriceRuleUseCase.Command(excursionId,
                new PriceRuleInput(pricePerPerson, List.of(), DEPARTURE, null, null, null, List.of(), 0)));
    }

    /** A PRIVATE group bracket rule: {@code base + perPerson Ã— pax} for parties sized {@code minPax..maxPax}. */
    protected void groupRule(UUID excursionId, int minPax, int maxPax, String base, String perPerson) {
        introducePriceRule.execute(new IntroducePriceRuleUseCase.Command(excursionId, new PriceRuleInput(
                null, List.of(new GroupBracketInput(minPax, maxPax, base, perPerson)),
                DEPARTURE, null, null, null, List.of(), 0)));
    }

    /** Attach a standard 3-tier cancellation policy (48hâ†’100%, 24hâ†’50%, else 0%) â€” required for a bookable quote. */
    protected void attachCancellation(UUID excursionId) {
        Excursion excursion = em.find(Excursion.class, excursionId);
        excursion.setCancellationPolicy(CancellationPolicy.create("Standard", null, List.of(
                new CancellationTier(48, 100, 0),
                new CancellationTier(24, 50, 0),
                new CancellationTier(0, 0, 0))));
        republishIfDemoted(excursionId);
        em.flush();
    }

    /**
     * Put the excursion back to PUBLISHED if an edit demoted it.
     *
     * <p>Several catalog edits automatically take a published excursion down (it lost, or is re-acquiring, a publish
     * requirement). These fixtures exercise pricing, not the publication lifecycle, and quoting now refuses an
     * unpublished excursion (catalog A1) â€” so setup restores the state each test assumes. A no-op when the excursion
     * is already published; UNPUBLISHED â†’ PUBLISHED is a legal transition.
     */
    protected void republishIfDemoted(UUID excursionId) {
        Excursion excursion = em.find(Excursion.class, excursionId);
        if (!excursion.isPublished()) {
            excursion.publish("fixture");
        }
    }

    /** Assign a per-area transfer rule priced in the excursion's currency, with a 30â€“45 min pickup window. */
    protected void assignArea(UUID excursionId, UUID areaId, String perPerson) {
        Excursion excursion = em.find(Excursion.class, excursionId);
        excursion.updateTransfer(new TransferEdit.AssignArea(
                areaId, new BigDecimal(perPerson), PickupTimeWindow.of(30, 45)));
        republishIfDemoted(excursionId);
        em.flush();
    }

    /** Launch a PERCENTAGE_DISCOUNT offer covering the departure + booking dates, so the quote applies it. */
    protected void launchPercentageOffer(UUID excursionId, int percent) {
        launchOffer.execute(new LaunchOfferUseCase.Command(excursionId, new OfferInput(
                OfferKind.PERCENTAGE_DISCOUNT, percent, null, 0,
                LocalDate.now(), LocalDate.now().plusDays(60),
                LocalDate.now(), LocalDate.now().plusDays(60),
                List.of(), 0)));
        em.flush();
    }

    /** Register an active excursionref booking field (its English label doubles as the display) and return its id. */
    protected UUID seedBookingField(String label, BookingFieldType type, List<String> options) {
        UUID id = bookingFieldUseCase.create(new BookingFieldUseCase.Create(
                new Translated<>(Map.of(Language.ENGLISH, label)), null, null, type, options, PrefillSource.NONE, 0,
                "tester"));
        bookingFieldUseCase.changeState(new BookingFieldUseCase.ChangeState(id, true));
        return id;
    }

    /** Assign booking fields (required/scope) to the excursion. */
    protected void assignBookingFields(UUID excursionId, List<BookingFieldAssignment> assignments) {
        setBookingFields.execute(new SetBookingFieldsUseCase.Command(excursionId, null, assignments));
        republishIfDemoted(excursionId);
        em.flush();
    }

    /**
     * Mint a {@code LIVE} {@code live_excursions} row for the excursion so it resolves as a live storefront card
     * ({@code ExcursionCardQueries.liveCard}) â€” a cart item is only shown once its excursion is live. Mirrors the
     * catalog's own live-query fixtures.
     */
    protected void makeLive(UUID excursionId) {
        ExcursionRow row = queries.byId(excursionId).orElseThrow();
        liveExcursions.save(LiveExcursion.create(excursionId, row.slug(), row.type(), row.transferRequirement(),
                row.confirmationMode(), FromPrice.of(new BigDecimal("100.00"), Currency.EUR), new BigDecimal("100.00"),
                List.of(), SocialProof.none()));
        em.flush();
    }

    /** Set the excursion's owning city (a loose id reference into {@code geography}) so the cart card can name it. */
    protected void setCity(UUID excursionId, UUID cityId) {
        em.find(Excursion.class, excursionId).setCity(cityId);
        em.flush();
    }

    // --- geography seeding -----------------------------------------------------------------------------------------

    /** A pickup area with a hotel in it; {@code hotelId} resolves to {@code areaId} via {@code GeographyQueries}. */
    protected record Pickup(UUID areaId, UUID hotelId) {
    }

    protected Pickup seedAreaWithHotel(String label) {
        UUID countryId = countryUseCase.create(new CountryUseCase.Create(
                "EG", new Translated<>(Map.of(Language.ENGLISH, "Egypt")), null, "tester"));
        UUID cityId = cityUseCase.create(new CityUseCase.Create(
                countryId, new Translated<>(Map.of(Language.ENGLISH, "Hurghada")), 0, "Africa/Cairo",
                Polygon.box(27.0, 33.0, 27.5, 33.9), null, "tester"));
        UUID areaId = areaUseCase.create(new AreaUseCase.Create(cityId, label + " area", 0,
                Polygon.box(27.1, 33.1, 27.2, 33.2), "tester"));
        UUID hotelId = locationUseCase.create(new LocationUseCase.Create(
                areaId, new Translated<>(Map.of(Language.ENGLISH, label + " hotel")), LocationType.HOTEL,
                null, null, null, null, "tester"));
        em.flush();
        return new Pickup(areaId, hotelId);
    }

    // --- add to cart + load ----------------------------------------------------------------------------------------

    /** Add an excursion to the cart and return the persisted item, re-read from the DB (JSON round-trip). */
    protected ExcursionCartItem addAndLoadItem(AddCartItemUseCase.ExcursionCommand command) {
        UUID itemId = addCartItem.execute(command).fold(
                success -> success,
                failure -> {
                    throw new AssertionError("add-to-cart failed: " + failure);
                });
        em.flush();
        em.clear(); // force the snapshots + breakdown to be deserialized back from the jsonb columns
        return em.find(ExcursionCartItem.class, itemId);
    }

    /** As {@link #addAndLoadItem} but returns just the priced breakdown. */
    protected ExcursionBreakdown addAndLoad(AddCartItemUseCase.ExcursionCommand command) {
        return (ExcursionBreakdown) addAndLoadItem(command).getBreakdown();
    }

    /** Add an excursion expecting a cart failure, returning the {@link CartException}. */
    protected CartException addExpectingFailure(AddCartItemUseCase.ExcursionCommand command) {
        return addCartItem.execute(command).fold(
                success -> {
                    throw new AssertionError("expected a failure but the item was added: " + success);
                },
                failure -> failure);
    }

    /** A guest excursion command for the default departure + slot; {@code pickupPlaceId} may be null (no transfer). */
    protected AddCartItemUseCase.ExcursionCommand command(String slug, UUID pickupPlaceId, int adults,
            List<Integer> children) {
        return command(UUID.randomUUID(), OwnerType.GUEST, slug, DEPARTURE, SLOT, pickupPlaceId, adults, children);
    }

    /** A fully specified excursion command (owner, departure date and slot are all explicit); no customer identity. */
    protected AddCartItemUseCase.ExcursionCommand command(UUID userId, OwnerType ownerType, String slug,
            LocalDate date, String slot, UUID pickupPlaceId, int adults, List<Integer> children) {
        return command(userId, ownerType, slug, date, slot, pickupPlaceId, adults, children, null, null);
    }

    /** As {@link #command(UUID, OwnerType, String, LocalDate, String, UUID, int, List)} but with customer identity for pre-fill. */
    protected AddCartItemUseCase.ExcursionCommand command(UUID userId, OwnerType ownerType, String slug,
            LocalDate date, String slot, UUID pickupPlaceId, int adults, List<Integer> children,
            String customerName, String customerEmail) {
        return new AddCartItemUseCase.ExcursionCommand(userId, ownerType, slug, date, slot, pickupPlaceId, adults,
                children, customerName, customerEmail);
    }

    // --- assertion helpers -----------------------------------------------------------------------------------------

    protected static Money eur(String amount) {
        return Money.of(new BigDecimal(amount), Currency.EUR);
    }

    /** Assert a priced line is {@code cost â†’ markupAmount â†’ sales} at the default 50 % markup. */
    protected static void assertLine(MarkedUpPrice line, String cost, String markupAmount, String sales) {
        assertThat(line.cost()).isEqualTo(eur(cost));
        assertThat(line.markupAmount()).isEqualTo(eur(markupAmount));
        assertThat(line.sales()).isEqualTo(eur(sales));
        assertThat(line.markupPercentage()).isEqualByComparingTo(MARKUP);
    }
}
