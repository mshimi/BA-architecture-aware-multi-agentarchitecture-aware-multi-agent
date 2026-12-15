package com.example.demo.cart.internal.cart.application;

import com.example.demo.cart.internal.cart.domain.Cart;
import com.example.demo.cart.internal.cart.domain.CartConfig;
import com.example.demo.cart.internal.cart.domain.CartException;
import com.example.demo.cart.internal.cart.domain.CartItem;
import com.example.demo.cart.internal.cart.domain.CartRepository;
import com.example.demo.cart.internal.cart.domain.CommercialsRefs;
import com.example.demo.cart.internal.cart.domain.Departure;
import com.example.demo.cart.internal.cart.domain.ExcursionCartItem;
import com.example.demo.cart.internal.cart.domain.ExcursionRef;
import com.example.demo.cart.internal.cart.domain.TransferBookingFieldsConfig;
import com.example.demo.cart.internal.cart.domain.TransferBookingFieldsConfigRepository;
import com.example.demo.cart.internal.cart.domain.TransferCartItem;
import com.example.demo.cart.internal.cart.domain.TransferContextualFields;
import com.example.demo.cart.TransferWay;
import com.example.demo.cart.internal.shared.AreaTransferSnapshot;
import com.example.demo.cart.BookingFields;
import com.example.demo.cart.ExcursionBreakdown;
import com.example.demo.cart.internal.shared.OwnerType;
import com.example.demo.cart.Party;
import com.example.demo.cart.PickupSnapshot;
import com.example.demo.cart.TransferBreakdown;
import com.example.demo.cart.internal.external.CatalogGateway;
import com.example.demo.cart.internal.external.CustomerGateway;
import com.example.demo.cart.internal.external.ExcursionRefGateway;
import com.example.demo.cart.internal.external.GeographyGateway;
import com.example.demo.cart.internal.external.MarkupGateway;
import com.example.demo.cart.internal.external.TransferGateway;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Adds an item to the owner's cart. The command is a sealed hierarchy — one record per service kind
 * ({@link ExcursionCommand}, {@link TransferCommand}) — so {@code execute} can pattern-match on the kind and build
 * the right cart item. Every command carries the owner ({@code userId} + {@link OwnerType}, always a guest or a
 * customer) and the travelling party; the rest is the service data taken from {@code AddToCartInput}.
 *
 * <p>All cross-module reads (pricing, markup, geography, customer profile) go through the booking module's
 * {@code external} anti-corruption gateways.
 */
@UseCase
@Transactional
public class AddCartItemUseCase {

    private final CartRepository cartRepository;
    private final CatalogGateway catalog;
    private final MarkupGateway markup;
    private final GeographyGateway geography;
    private final CustomerGateway customers;
    private final TransferGateway transfers;
    private final ExcursionRefGateway excursionRef;
    private final TransferBookingFieldsConfigRepository transferFieldsConfig;
    private final java.time.Clock clock;

    AddCartItemUseCase(CartRepository cartRepository, CatalogGateway catalog, MarkupGateway markup,
            GeographyGateway geography, CustomerGateway customers, TransferGateway transfers,
            ExcursionRefGateway excursionRef, TransferBookingFieldsConfigRepository transferFieldsConfig,
            java.time.Clock clock) {
        this.clock = clock;
        this.cartRepository = cartRepository;
        this.catalog = catalog;
        this.markup = markup;
        this.geography = geography;
        this.customers = customers;
        this.transfers = transfers;
        this.excursionRef = excursionRef;
        this.transferFieldsConfig = transferFieldsConfig;
    }

    /**
     * Add the item described by {@code command} to the owner's cart. Returns the new item's id on success, or a
     * {@link CartException} on a cart-rule violation (duplicate, cart full, or a per-kind limit reached).
     */
    public Result<UUID, CartException> execute(Command command) {
        // Locking read (A1): the duplicate rule and the element/kind limits are checked against what is already in
        // the cart, so two simultaneous adds — a double-click on "Add to cart", exactly what DuplicateItem exists
        // for — both loaded the cart before either saved, both passed, and both inserted. The second request now
        // waits and re-reads, so it sees the first item and refuses it.
        Cart cart = cartRepository.getByUserIdAndTypeForUpdate(command.userId(), command.ownerType());
        try {
            CartItem item = buildItem(command, cart.config());
            cart.addNewItem(item);
            cartRepository.save(cart);
            return Result.success(item.id());
        } catch (CartException failure) {
            return Result.failure(failure);
        }
    }

    /**
     * Resolve the chosen pickup place (a hotel) to its geography summary — its {@code areaId} prices the transfer via
     * the catalog and the summary is frozen onto the item as a {@link PickupSnapshot}. {@code null} when no pickup was
     * chosen; an unknown place is a failure.
     */
    private GeographyGateway.PickupInfo resolvePickup(UUID pickupPlaceId) {
        if (pickupPlaceId == null) {
            return null;
        }
        return geography.pickup(pickupPlaceId)
                .orElseThrow(() -> new CartException.NotPriceable("unknown pickup place: " + pickupPlaceId));
    }

    /** Build the concrete cart item for the command's kind. */
    private CartItem buildItem(Command command, CartConfig config) {
        return switch (command) {
            case ExcursionCommand excursion -> buildExcursionItem(excursion, config);
            case TransferCommand transfer -> buildTransferItem(transfer, config);
        };
    }

    private ExcursionCartItem buildExcursionItem(ExcursionCommand command, CartConfig config) {
        GeographyGateway.PickupInfo pickup = resolvePickup(command.pickupPlaceId());
        UUID areaId = pickup == null ? null : pickup.areaId();

        CatalogGateway.Quote quote = catalog.quote(command.excursionSlug(), command.date(), command.timeSlot(),
                command.adults(), command.children(), areaId).fold(
                        success -> success,
                        failure -> {
                            throw new CartException.NotPriceable(failure.name());
                        });

        // Resolve the platform markup for this supplier's excursion; applied to each NET price below.
        MarkupGateway.MarkupInfo markupInfo = markup.forExcursion(quote.excursionId(), quote.supplierId());
        BigDecimal percentage = markupInfo.percentage();

        // Collect the supplier NET price of each pax line; the markup is applied by the domain when the breakdown
        // is priced (see ExcursionBreakdown.priced).
        List<ExcursionBreakdown.PaxNet> pax = new ArrayList<>();
        if (quote.adultNet() != null) {
            // SHARED: the quote prices each adult and child individually.
            for (int adult = 0; adult < command.adults(); adult++) {
                pax.add(new ExcursionBreakdown.PaxNet(ExcursionBreakdown.PaxType.ADULT, null, quote.adultNet()));
            }
            for (CatalogGateway.Quote.ChildNet child : quote.childNets()) {
                pax.add(new ExcursionBreakdown.PaxNet(ExcursionBreakdown.PaxType.CHILD, child.age(), child.net()));
            }
        } else {
            // PRIVATE: one flat group price for the whole party (children fold into the head count) — a single line,
            // never divided per person.
            pax.add(new ExcursionBreakdown.PaxNet(ExcursionBreakdown.PaxType.GROUP, null, quote.net()));
        }

        CatalogGateway.Quote.Transfer transfer = quote.transfer();
        // A pickup was chosen but this excursion/area offers no transfer there — a front-end error, not bookable.
        if (areaId != null && (transfer == null || !transfer.available())) {
            throw new CartException.NotPriceable("the requested pickup is not available for this excursion");
        }
        boolean hasTransfer = transfer != null && transfer.available();
        AreaTransferSnapshot areaTransfer = hasTransfer
                ? new AreaTransferSnapshot(transfer.areaId(), transfer.pickupEarliestMinutes(),
                        transfer.pickupLatestMinutes(), transfer.perPerson(), transfer.total())
                : null;

        // Freeze the chosen pickup place (hotel) onto the item, independent of later geography changes.
        PickupSnapshot pickupSnapshot = pickup == null
                ? null
                : new PickupSnapshot(pickup.id(), pickup.slug(), pickup.name(), pickup.areaId(), pickup.type());

        // Freeze the excursion's custom booking fields with answer slots (per scope + participant count),
        // pre-filling from the signed-in customer's known data where a field declares a prefill source.
        BookingFields bookingFields = bookingFieldsSnapshot(command, quote,
                command.adults() + command.children().size());

        return ExcursionCartItem.builder()
                .ownerId(command.userId())
                .ownerType(command.ownerType())
                .markup(markupInfo.markupId())
                .excursion(ExcursionRef.of(quote.excursionId(), command.excursionSlug()))
                .departure(Departure.of(command.date(), command.timeSlot(), quote.zoneId()))
                .pickup(pickupSnapshot)
                .commercials(CommercialsRefs.of(quote.scheduleId(), quote.priceRuleId(), quote.offerId(),
                        areaTransfer, quote.cancellation(), quote.childrenPolicyId()))
                .party(Party.of(command.adults(), command.children()))
                .holdMinutes(config.holdMinutes())
                .pax(pax)
                .offerSaving(quote.offerSaving())
                .transferTotal(hasTransfer ? transfer.total() : null)
                .markupPercentage(percentage)
                .bookingFields(bookingFields)
                .onRequest(quote.onRequest())
                .build(clock.instant());
    }

    /**
     * Map the quote's booking-field descriptors to the frozen booking-local structure. Each slot starts empty; for a
     * signed-in customer, a field that declares a {@link CatalogGateway.Quote.Prefill} source is pre-seeded from their
     * known data — identity (name / email) off the command, profile data (phone / nationality / birthdate) loaded
     * lazily (only when some field needs it) via the customer gateway. Guests get empty slots. The seeded value is an
     * editable default.
     */
    private BookingFields bookingFieldsSnapshot(ExcursionCommand command, CatalogGateway.Quote quote,
            int participants) {
        List<CatalogGateway.Quote.FieldDef> defs = quote.bookingFields();
        boolean customer = command.ownerType() == OwnerType.CUSTOMER;
        boolean needsProfile = customer && defs.stream().anyMatch(def -> isProfileSource(def.prefill()));
        CustomerGateway.ProfileInfo profile = needsProfile
                ? customers.prefillProfile(command.userId()).orElse(null)
                : null;
        List<BookingFields.Field> fields = defs.stream()
                .map(def -> BookingFields.Field.empty(def.id(), def.code(), def.type(), def.label(),
                        def.placeholder(), def.helpText(), def.options(), def.required(), def.scope(),
                        def.sortOrder(), participants,
                        customer ? prefillValue(def.prefill(), command, profile) : null))
                .toList();
        // The amendment rule is frozen with the fields it governs: the terms shown at checkout are the ones
        // honoured, even if the supplier changes them between add-to-cart and payment.
        return new BookingFields(fields, quote.bookingFieldAmendment());
    }

    /** Whether the prefill source draws from the saved profile (vs. identity data already on the command). */
    private static boolean isProfileSource(CatalogGateway.Quote.Prefill source) {
        return source == CatalogGateway.Quote.Prefill.CUSTOMER_PHONE
                || source == CatalogGateway.Quote.Prefill.CUSTOMER_NATIONALITY
                || source == CatalogGateway.Quote.Prefill.CUSTOMER_BIRTHDATE;
    }

    /** Resolve a field's prefill value from the customer's identity + profile; {@code null} when unknown / NONE. */
    private static String prefillValue(CatalogGateway.Quote.Prefill source, ExcursionCommand command,
            CustomerGateway.ProfileInfo profile) {
        return switch (source == null ? CatalogGateway.Quote.Prefill.NONE : source) {
            case NONE -> null;
            case CUSTOMER_FULL_NAME -> command.customerName();
            case CUSTOMER_EMAIL -> command.customerEmail();
            case CUSTOMER_PHONE -> profile == null ? null : profile.phone();
            case CUSTOMER_NATIONALITY -> profile == null ? null : profile.nationality();
            case CUSTOMER_BIRTHDATE -> profile == null || profile.birthdate() == null
                    ? null : profile.birthdate().toString();
        };
    }

    /**
     * Price and freeze each way of the transfer: resolve its pickup + drop-off hotels, quote the trip (NET) from the
     * transfers module, mark it up, and build the frozen {@link TransferWay} snapshot plus the per-way NET line. The
     * first (outbound) leg's markup id is recorded on the item; a leg that cannot be priced (not live, outside its
     * booking window, or over capacity) or an unknown place fails the whole add as {@link CartException.NotPriceable}.
     */
    private TransferCartItem buildTransferItem(TransferCommand command, CartConfig config) {
        Party party = Party.of(command.adults(), command.children());
        int pax = party.pax();
        List<TransferWay> ways = new ArrayList<>();
        List<TransferBreakdown.WayNet> wayNets = new ArrayList<>();
        UUID markupId = null;

        List<TransferCommand.Way> requested = command.ways();
        for (int i = 0; i < requested.size(); i++) {
            TransferCommand.Way way = requested.get(i);
            TransferBreakdown.Leg leg = i == 0 ? TransferBreakdown.Leg.OUTBOUND : TransferBreakdown.Leg.RETURN;

            PickupSnapshot pickup = pickupSnapshot(way.pickupPlaceId());
            PickupSnapshot dropoff = pickupSnapshot(way.dropoffPlaceId());

            TransferGateway.Quote quote = transfers.quote(
                            way.tripId(), LocalDateTime.of(way.date(), way.time()), pax, command.extras())
                    .fold(success -> success, failure -> {
                        throw new CartException.NotPriceable("transfer " + way.tripId() + ": " + failure.name());
                    });

            MarkupGateway.MarkupInfo markupInfo = markup.forTransfer(quote.supplierId());
            if (i == 0) {
                markupId = markupInfo.markupId();
            }

            // The zone comes FROM THE TRANSFER — the transfers module resolved it from the route's start area
            // when it built the live projection, and that is the authority on where this drive runs. Re-deriving
            // it here from the pickup place would be a second opinion on the same question, free to disagree with
            // the one the booking window was already judged against.
            ways.add(toWay(leg, way, quote, pickup, dropoff, quote.zoneId()));
            wayNets.add(new TransferBreakdown.WayNet(leg, quote.net(), markupInfo.percentage()));
        }

        // Freeze the transfer's booking fields: the global admin-managed general set + the built-in per-leg
        // airport/hotel logistics fields, all main-traveller (PER_BOOKING) and seeded empty (prefilled for a customer).
        BookingFields transferFields = transferFieldsSnapshot(command, ways);

        return TransferCartItem.create(command.userId(), command.ownerType(), markupId, party,
                config.holdMinutes(), ways, wayNets, transferFields, clock.instant());
    }

    /**
     * Build the transfer's frozen booking fields — two sources merged into one {@link BookingFields}, all
     * {@code PER_BOOKING} (main traveller only). The <em>general</em> fields come from the global
     * {@link TransferBookingFieldsConfig} (admin-assigned reusable excursionref definitions, resolved via the
     * {@link ExcursionRefGateway}; a since-deleted field is skipped), seeded empty and pre-filled from a signed-in
     * customer's known data where a field declares a prefill source. The <em>contextual</em> fields are built-in and
     * generated per leg from each place type by {@link TransferContextualFields}. Guests get empty slots throughout.
     */
    private BookingFields transferFieldsSnapshot(TransferCommand command, List<TransferWay> ways) {
        List<TransferBookingFieldsConfig.Assignment> assignments = transferFieldsConfig.findActiveOrDefault()
                .assignments();
        // Parallel to assignments (null where a since-deleted field no longer resolves).
        List<ExcursionRefGateway.FieldDefInfo> defs = assignments.stream()
                .map(a -> excursionRef.bookingField(a.bookingFieldId()).orElse(null))
                .toList();

        boolean customer = command.ownerType() == OwnerType.CUSTOMER;
        boolean needsProfile = customer && defs.stream()
                .anyMatch(def -> def != null && isProfileSource(def.prefill()));
        CustomerGateway.ProfileInfo profile = needsProfile
                ? customers.prefillProfile(command.userId()).orElse(null)
                : null;

        List<BookingFields.Field> fields = new ArrayList<>();
        for (int i = 0; i < assignments.size(); i++) {
            ExcursionRefGateway.FieldDefInfo def = defs.get(i);
            if (def == null) {
                continue; // an assigned field was deleted from the reference table — drop it from this booking
            }
            TransferBookingFieldsConfig.Assignment assignment = assignments.get(i);
            String prefill = customer ? transferPrefillValue(def.prefill(), command, profile) : null;
            fields.add(BookingFields.Field.empty(def.id(), def.code(), def.type(), def.label(), def.placeholder(),
                    def.helpText(), def.options(), assignment.required(), BookingFields.Scope.PER_BOOKING,
                    assignment.sortOrder(), 1, prefill));
        }
        fields.addAll(TransferContextualFields.forWays(ways));
        return new BookingFields(fields);
    }

    /** Whether the prefill source draws from the saved profile (vs. identity data already on the command). */
    private static boolean isProfileSource(ExcursionRefGateway.Prefill source) {
        return source == ExcursionRefGateway.Prefill.CUSTOMER_PHONE
                || source == ExcursionRefGateway.Prefill.CUSTOMER_NATIONALITY
                || source == ExcursionRefGateway.Prefill.CUSTOMER_BIRTHDATE;
    }

    /** Resolve a general field's prefill value from the customer's identity + profile; {@code null} when unknown / NONE. */
    private static String transferPrefillValue(ExcursionRefGateway.Prefill source, TransferCommand command,
            CustomerGateway.ProfileInfo profile) {
        return switch (source == null ? ExcursionRefGateway.Prefill.NONE : source) {
            case NONE -> null;
            case CUSTOMER_FULL_NAME -> command.customerName();
            case CUSTOMER_EMAIL -> command.customerEmail();
            case CUSTOMER_PHONE -> profile == null ? null : profile.phone();
            case CUSTOMER_NATIONALITY -> profile == null ? null : profile.nationality();
            case CUSTOMER_BIRTHDATE -> profile == null || profile.birthdate() == null
                    ? null : profile.birthdate().toString();
        };
    }

    /** Resolve a required pickup / drop-off place (a hotel) to a frozen snapshot; an unknown place is a failure. */
    private PickupSnapshot pickupSnapshot(UUID placeId) {
        GeographyGateway.PickupInfo info = geography.pickup(placeId)
                .orElseThrow(() -> new CartException.NotPriceable("unknown place: " + placeId));
        return new PickupSnapshot(info.id(), info.slug(), info.name(), info.areaId(), info.type());
    }

    /** Build one leg's frozen snapshot from the quote + the requested places. */
    private static TransferWay toWay(TransferBreakdown.Leg leg, TransferCommand.Way way, TransferGateway.Quote quote,
            PickupSnapshot pickup, PickupSnapshot dropoff, String zoneId) {
        TransferGateway.Quote.Vehicle v = quote.vehicle();
        TransferWay.Vehicle vehicle = new TransferWay.Vehicle(v.make(), v.model(), v.category(), v.maxPax(),
                v.imageId(), new TransferWay.Features(v.features().airConditioning(), v.features().wifi(),
                        v.features().childSeat(), v.features().wheelchairAccessible()));
        return new TransferWay(leg, way.tripId(), quote.supplierId(), pickup, dropoff, way.date(), way.time(), vehicle,
                quote.route().startAreaName(), quote.route().targetAreaName(), quote.cancellation(),
                quote.horizonDays(), quote.releaseHours(), zoneId);
    }

    /** What to add to the cart — a sealed hierarchy per service kind. Every kind carries the owner and party. */
    public sealed interface Command permits ExcursionCommand, TransferCommand {

        /** The owner's id — a customer id or a guest id, per {@link #ownerType()}. */
        UUID userId();

        /** Who owns the cart: a {@code GUEST} or a {@code CUSTOMER}. */
        OwnerType ownerType();

        /** Number of adults in the party. */
        int adults();

        /** The children's ages (one entry per child); never null. */
        List<Integer> children();
    }

    /**
     * Add an excursion — the owner and party plus the data from {@code AddToCartInput.ExcursionServiceInput}.
     * {@code pickupPlaceId} is optional (null = no pickup); the rest is required. {@code customerName} /
     * {@code customerEmail} are the signed-in customer's identity (from the authenticated principal), used to
     * pre-fill booking fields; both {@code null} for a guest.
     */
    public record ExcursionCommand(UUID userId, OwnerType ownerType, String excursionSlug, LocalDate date,
            String timeSlot, UUID pickupPlaceId, int adults, List<Integer> children,
            String customerName, String customerEmail) implements Command {

        public ExcursionCommand {
            Objects.requireNonNull(userId, "userId must not be null");
            Objects.requireNonNull(ownerType, "ownerType must not be null");
            Objects.requireNonNull(excursionSlug, "excursionSlug must not be null");
            Objects.requireNonNull(date, "date must not be null");
            Objects.requireNonNull(timeSlot, "timeSlot must not be null");
            children = children == null ? List.of() : List.copyOf(children);
        }
    }

    /**
     * Add a transfer — the owner and party plus the journey's {@link Way ways} (1 = one-way, 2 = round trip) and any
     * selected {@code extras} (extra ids; each consumes vehicle capacity, none is charged), taken from
     * {@code AddToCartInput.TransferServiceInput}. {@code customerName} / {@code customerEmail} are the signed-in
     * customer's identity (from the authenticated principal), used to pre-fill the general booking fields; both
     * {@code null} for a guest.
     */
    public record TransferCommand(UUID userId, OwnerType ownerType, int adults, List<Integer> children,
            List<Way> ways, List<UUID> extras, String customerName, String customerEmail) implements Command {

        public TransferCommand {
            Objects.requireNonNull(userId, "userId must not be null");
            Objects.requireNonNull(ownerType, "ownerType must not be null");
            children = children == null ? List.of() : List.copyOf(children);
            ways = ways == null ? List.of() : List.copyOf(ways);
            extras = extras == null ? List.of() : List.copyOf(extras);
        }

        /** One leg of the journey — the selected trip and its exact pickup / drop-off places, date and time. */
        public record Way(UUID tripId, UUID pickupPlaceId, UUID dropoffPlaceId, LocalDate date, LocalTime time) {
        }
    }
}
