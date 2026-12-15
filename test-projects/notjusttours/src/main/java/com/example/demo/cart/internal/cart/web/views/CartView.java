package com.example.demo.cart.internal.cart.web.views;

import com.example.demo.cart.internal.shared.AreaTransferSnapshot;
import com.example.demo.cart.BookingFieldAmendment;
import com.example.demo.cart.BookingFields;
import com.example.demo.cart.internal.cart.domain.Cart;
import com.example.demo.cart.internal.cart.domain.CartItem;
import com.example.demo.cart.CancellationSnapshot;
import com.example.demo.cart.ExcursionBreakdown;
import com.example.demo.cart.internal.cart.domain.ExcursionCartItem;
import com.example.demo.cart.internal.cart.domain.TransferCartItem;
import com.example.demo.cart.TransferWay;
import com.example.demo.cart.MarkedUpPrice;
import com.example.demo.cart.PickupSnapshot;
import com.example.demo.cart.TransferBreakdown;
import com.example.demo.cart.internal.external.CatalogGateway;
import com.example.demo.cart.internal.external.CurrencyGateway;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * The <strong>storefront</strong> read model of a shopping cart ({@code GET /api/cart/items} and the
 * booking-fields PATCH responses) — deliberately <em>sales-only</em> and trimmed to exactly what the
 * storefront renders. The domain {@link Cart} (the use-case / queries result) carries the full pricing —
 * supplier cost, markup, FX, per-traveller lines, the frozen cancellation tiers; none of that crosses
 * this view, because the endpoint is reachable by every guest and anything serialized here is visible in
 * the browser. Admin / supplier surfaces get their own views over the same domain data when they land —
 * never widen this one.
 *
 * <p>Every amount is the <em>sales</em> price converted to the visitor's {@link #currency display
 * currency} via the {@link CurrencyGateway}, flattened to a plain {@link BigDecimal}. The frozen
 * cancellation policy is reduced to its customer-facing terms ({@link CancellationView}: refund tiers
 * only) so the storefront can compute "free cancellation / X% refund until &lt;deadline&gt;" from the
 * departure date + time slot.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CartView(Currency currency, List<CartItemView> items) {

    /**
     * Assemble the cart view in the display currency — one polymorphic {@link CartItemView} per cart item, in cart
     * order. {@code cards} carries the freshly-resolved live-excursion card (title / type / cover image / city +
     * country) per excursion item id; an excursion item <strong>absent from the map is dropped</strong> (no longer
     * live). Transfer items render from their frozen snapshots (no live-card lookup).
     */
    public static CartView of(Cart cart, Currency displayCurrency, CurrencyGateway converter,
            Map<UUID, ExcursionCardData> cards) {
        List<CartItemView> items = cart.items().stream()
                .map(item -> toView(item, displayCurrency, converter, cards))
                .filter(Objects::nonNull)
                .toList();
        return new CartView(displayCurrency, items);
    }

    /** Map one domain cart item to its view, or {@code null} to drop it (an excursion no longer live). */
    private static CartItemView toView(CartItem item, Currency display, CurrencyGateway converter,
            Map<UUID, ExcursionCardData> cards) {
        if (item instanceof ExcursionCartItem excursion) {
            ExcursionCardData card = cards.get(excursion.id());
            return card == null ? null : ExcursionItemView.of(excursion, display, converter, card);
        }
        if (item instanceof TransferCartItem transfer) {
            return TransferItemView.of(transfer, display, converter);
        }
        return null;
    }

    /**
     * {@link #of}, but for a RECEIPT — an order past checkout, where a line was paid for and therefore
     * renders no matter what happened to its excursion since (W11: the live-card drop is a freshness gate
     * for shopping, not a fact about a purchase). A line whose card is gone falls back to what the item
     * froze — the slug, humanized, as its title; no cover, no meeting point — which is thin, but present
     * and honest, where the drop simply made the money disappear.
     */
    public static CartView ofReceipt(Cart cart, Currency displayCurrency, CurrencyGateway converter,
            Map<UUID, ExcursionCardData> cards) {
        List<CartItemView> items = cart.items().stream()
                .map(item -> {
                    if (item instanceof ExcursionCartItem excursion) {
                        ExcursionCardData card = cards.getOrDefault(excursion.id(), fallbackCard(excursion));
                        return (CartItemView) ExcursionItemView.of(excursion, displayCurrency, converter, card);
                    }
                    return toView(item, displayCurrency, converter, cards);
                })
                .filter(Objects::nonNull)
                .toList();
        return new CartView(displayCurrency, items);
    }

    /** The card a dead line renders with: the frozen slug as a readable title, everything else absent. */
    private static ExcursionCardData fallbackCard(ExcursionCartItem item) {
        String slug = item.getExcursion() == null ? null : item.getExcursion().slug();
        Translated<String> title = slug == null ? null
                : new Translated<>(Map.of(com.example.demo.language.Language.ENGLISH, humanize(slug)));
        return new ExcursionCardData(title, null, null, null, null, null, null);
    }

    /** "luxor-day-trip" → "Luxor day trip" — a slug is the one name the item is guaranteed to have frozen. */
    private static String humanize(String slug) {
        String words = slug.replace('-', ' ').replace('_', ' ').trim();
        return words.isEmpty() ? slug : Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    /**
     * The polymorphic cart item — an excursion or a transfer — tagged by a {@code serviceType} discriminator in the
     * JSON, mirroring the domain's {@link CartItem} parent + its subtypes (and the {@code Breakdown} sealed
     * hierarchy). ({@code serviceType}, not {@code type}, because an excursion already carries its own
     * {@code type} = SHARED / PRIVATE.)
     */
    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "serviceType")
    @JsonSubTypes({
        @JsonSubTypes.Type(value = ExcursionItemView.class, name = "EXCURSION"),
        @JsonSubTypes.Type(value = TransferItemView.class, name = "TRANSFER")
    })
    public sealed interface CartItemView permits ExcursionItemView, TransferItemView {

        /** The cart item id. */
        UUID id();

        /** The item total (sales) in the display currency — used for the order-level gross sum. */
        BigDecimal total();
    }

    /**
     * One excursion in the cart: its live card fields (title / type / cover image / city + country, resolved fresh),
     * what was booked, the chosen pickup, and its sales-only breakdown in the display currency.
     *
     * <p>{@code onRequest} is the frozen supplier-confirmation flag — {@code true} means this line cannot be paid
     * until the supplier confirms it, so the storefront badges it and the checkout splits its totals accordingly.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ExcursionItemView(UUID id, String excursionSlug, Translated<String> title,
            CatalogGateway.ExcursionKind type, UUID coverImageId, Translated<String> city,
            Translated<String> country, LocalDate date, String timeSlot, int adults, List<Integer> childAges,
            PickupView pickup, MeetingPointView meetingPoint, BreakdownView breakdown,
            CancellationView cancellation, BookingFieldsView bookingFields, boolean onRequest, Instant validUntil)
            implements CartItemView {

        static ExcursionItemView of(ExcursionCartItem item, Currency display, CurrencyGateway converter,
                ExcursionCardData card) {
            ExcursionBreakdown bd = (ExcursionBreakdown) item.getBreakdown();
            Currency from = bd.currency();
            PickupView pickup = PickupView.of(item.getPickupSnapshot(), item.getCommercials().areaTransferSnapshot());
            return new ExcursionItemView(
                    item.id(),
                    item.getExcursion().slug(),
                    card.title(),
                    card.type(),
                    card.coverImageId(),
                    card.city(),
                    card.country(),
                    item.getDeparture().date(),
                    item.getDeparture().timeSlot(),
                    item.getParty().adults(),
                    item.getParty().children(),
                    pickup,
                    // Without a hotel pickup the guest must get to the meeting point themselves — send it
                    // (fresh from the live card) only then; with a pickup it is dead weight.
                    pickup == null ? MeetingPointView.of(card) : null,
                    BreakdownView.of(bd, from, display, converter),
                    CancellationView.of(item.getCommercials().cancellationSnapshot()),
                    BookingFieldsView.of(item.getBookingFields()),
                    item.onRequest(),
                    // The item's hold deadline — the storefront counts down and refreshes when it passes,
                    // dropping the now-expired item (the cart query excludes items past valid_until).
                    item.validUntil());
        }

        /** The item total (sales) — the excursion breakdown's grand total. Not serialized (it lives in the breakdown). */
        @JsonIgnore
        @Override
        public BigDecimal total() {
            return breakdown() == null ? BigDecimal.ZERO : breakdown().total();
        }
    }

    /**
     * Where guests meet when no hotel pickup is arranged: the live excursion's per-language meeting-point
     * {@code description} and its language-neutral {@code address}. Present only on items without a
     * {@link PickupView pickup}, and {@code null} when the excursion defines no meeting point.
     */
    public record MeetingPointView(Translated<String> description, String address) {

        static MeetingPointView of(ExcursionCardData card) {
            if (card.meetingPointDescription() == null && card.meetingPointAddress() == null) {
                return null;
            }
            return new MeetingPointView(card.meetingPointDescription(), card.meetingPointAddress());
        }
    }

    /**
     * The customer-facing terms of the item's frozen cancellation policy: its <em>refunding</em> tiers
     * (percent &gt; 0, most-hours-first — zero-refund tiers say nothing and are dropped). {@code null} when
     * the item froze no policy; an <em>empty</em> {@code tiers} list means non-refundable. Deliberately no
     * policy id / name — internal configuration stays off the storefront.
     */
    public record CancellationView(List<TierView> tiers) {

        static CancellationView of(CancellationSnapshot snapshot) {
            if (snapshot == null) {
                return null;
            }
            return new CancellationView(snapshot.tiers().stream()
                    .filter(tier -> tier.refundPercent() > 0)
                    .map(tier -> new TierView(tier.hoursBeforeDeparture(), tier.refundPercent()))
                    .sorted(Comparator.comparingInt(TierView::hoursBeforeDeparture).reversed())
                    .toList());
        }

        /** Cancelling at least {@code hoursBeforeDeparture} before the start refunds {@code refundPercent}%. */
        public record TierView(int hoursBeforeDeparture, int refundPercent) {
        }
    }

    /**
     * The resolved display fields for one cart item's excursion: the catalog live card ({@code title} / {@code type} /
     * {@code coverImageId} / meeting point) plus the city + country names hydrated from geography ({@code null} when
     * the city no longer resolves). Built by the cart-view assembler and threaded into {@link ExcursionItemView#of}.
     */
    public record ExcursionCardData(Translated<String> title, CatalogGateway.ExcursionKind type,
            UUID coverImageId, Translated<String> city, Translated<String> country,
            Translated<String> meetingPointDescription, String meetingPointAddress) {
    }

    /**
     * The excursion's booking fields with the customer's answers and derived state — {@code complete} for the whole
     * item (nothing required missing, nothing invalid) and per-field {@code filled} / {@code valid}. Absent when the
     * excursion has no booking fields.
     *
     * <p>{@code amendable} is the excursion's amendment <em>policy</em> as frozen onto this item, so checkout can
     * warn before the guest pays ("these answers cannot be changed after booking"). The deadline that goes with
     * it is deliberately not here — at checkout the only question is whether changing them will be possible at
     * all; the booking detail carries the cut-off once there is a trip to count down to. <strong>Omitted</strong>
     * (not false) when no rule was frozen — a transfer's fields, which have none, or an item added before the
     * rule existed — so an absent value never reads as a denial.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record BookingFieldsView(boolean complete, Boolean amendable, List<FieldView> fields) {

        static BookingFieldsView of(BookingFields bookingFields) {
            return bookingFields == null ? null : of(bookingFields, bookingFields.complete());
        }

        /** With an externally judged {@code complete} — transfers fold in the contextual time windows. */
        static BookingFieldsView of(BookingFields bookingFields, boolean complete) {
            if (bookingFields == null || bookingFields.fields().isEmpty()) {
                return null;
            }
            BookingFieldAmendment amendment = bookingFields.amendment();
            return new BookingFieldsView(complete,
                    amendment == null ? null : amendment.allowed(),
                    bookingFields.fields().stream().map(FieldView::of).toList());
        }
    }

    /**
     * One booking field: its frozen definition + assignment, the customer's answers, and its derived state. The
     * translated {@code placeholder} / {@code helpText} are the input hints the checkout form renders under each
     * field (both nullable — omitted from the JSON when absent).
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record FieldView(UUID fieldId, String code, BookingFields.FieldType type, Translated<String> label,
            Translated<String> placeholder, Translated<String> helpText, List<String> options, boolean required,
            BookingFields.Scope scope, int sortOrder, List<AnswerView> answers, boolean filled, boolean valid) {

        static FieldView of(BookingFields.Field field) {
            return new FieldView(field.fieldId(), field.code(), field.type(), field.label(),
                    field.placeholder(), field.helpText(), field.options(),
                    field.required(), field.scope(), field.sortOrder(),
                    field.answers().stream()
                            .map(answer -> new AnswerView(answer.participantIndex(), answer.value()))
                            .toList(),
                    field.filled(), field.valid());
        }
    }

    /** One answer slot: {@code participantIndex} is null for PER_BOOKING, the 0-based slot for PER_PARTICIPANT. */
    public record AnswerView(Integer participantIndex, String value) {
    }

    /**
     * The chosen pickup place (hotel) and its frozen pickup window — the two bounds as minutes before the
     * excursion start, from the item's {@link AreaTransferSnapshot} ({@code null} when the transfer froze
     * no window). The storefront renders "Pickup between &lt;start − a&gt; and &lt;start − b&gt;" from
     * these plus the departure date + time slot. {@code null} when no pickup was chosen.
     */
    public record PickupView(Translated<String> name, Integer earliestMinutes, Integer latestMinutes) {

        static PickupView of(PickupSnapshot snapshot, AreaTransferSnapshot transfer) {
            if (snapshot == null) {
                return null;
            }
            return new PickupView(snapshot.name(),
                    transfer == null ? null : transfer.pickupEarliestMinutes(),
                    transfer == null ? null : transfer.pickupLatestMinutes());
        }
    }

    /**
     * The sales-only breakdown in the display currency: the excursion price, the offer saving, the price after the
     * offer, the transfer surcharge, and the item total ({@code excursionFinal + transfer}).
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record BreakdownView(BigDecimal excursion, BigDecimal offer, BigDecimal excursionFinal,
            BigDecimal transfer, BigDecimal total) {

        static BreakdownView of(ExcursionBreakdown bd, Currency from, Currency to, CurrencyGateway c) {
            return new BreakdownView(
                    sales(bd.excursion(), from, to, c),
                    sales(bd.offer(), from, to, c),
                    convert(bd.excursionFinal(), from, to, c),
                    sales(bd.transfer(), from, to, c),
                    convert(bd.grandTotal(), from, to, c));
        }
    }

    /**
     * One transfer in the cart: its direction, party, per-leg ways (pickup / drop-off, route, date/time, vehicle,
     * cancellation, per-way price) and the item total — all sales-only in the display currency, built from the
     * frozen snapshots on the item.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record TransferItemView(UUID id, TransferBreakdown.Direction direction, int adults,
            List<Integer> childAges, List<TransferWayView> ways, BigDecimal total,
            BookingFieldsView bookingFields, Instant validUntil)
            implements CartItemView {

        static TransferItemView of(TransferCartItem item, Currency display, CurrencyGateway converter) {
            TransferBreakdown bd = (TransferBreakdown) item.getBreakdown();
            Currency from = bd.currency();
            List<TransferWay> snapshots = item.getWays();
            List<TransferBreakdown.WayPrice> prices = bd.ways();
            List<TransferWayView> ways = new ArrayList<>();
            for (int i = 0; i < snapshots.size(); i++) {
                TransferBreakdown.WayPrice price = i < prices.size() ? prices.get(i) : null;
                ways.add(TransferWayView.of(snapshots.get(i), price, from, display, converter));
            }
            // Same BookingFieldsView shape + JSON key as the excursion item, so the checkout form renders both
            // uniformly; the storefront groups the transfer's fields (general vs per-leg logistics) by field code.
            return new TransferItemView(item.id(), item.getDirection(), item.getParty().adults(),
                    item.getParty().children(), ways, convert(bd.grandTotal(), from, display, converter),
                    BookingFieldsView.of(item.getTransferFields(), item.bookingComplete()), item.validUntil());
        }
    }

    /**
     * One leg of a transfer: the pickup / drop-off place names, the route area names, the pickup date + time, the
     * vehicle, the customer-facing cancellation terms and the leg's sales price in the display currency.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record TransferWayView(TransferBreakdown.Leg leg, Translated<String> pickup, Translated<String> dropoff,
            String startArea, String targetArea, LocalDate date, LocalTime time, TransferVehicleView vehicle,
            CancellationView cancellation, BigDecimal price) {

        static TransferWayView of(TransferWay w, TransferBreakdown.WayPrice price, Currency from, Currency to,
                CurrencyGateway c) {
            return new TransferWayView(w.leg(),
                    w.pickup() == null ? null : w.pickup().name(),
                    w.dropoff() == null ? null : w.dropoff().name(),
                    w.startAreaName(), w.targetAreaName(), w.date(), w.time(),
                    TransferVehicleView.of(w.vehicle()),
                    CancellationView.of(w.cancellation()),
                    price == null ? null : convert(price.price().sales(), from, to, c));
        }
    }

    /** The vehicle serving a leg — make / model / category / capacity / cover image. */
    public record TransferVehicleView(String make, String model, String category, int maxPax, UUID imageId) {

        static TransferVehicleView of(TransferWay.Vehicle v) {
            return v == null ? null : new TransferVehicleView(v.make(), v.model(), v.category(), v.maxPax(), v.imageId());
        }
    }

    /** The sales part of a marked-up price, converted to the display currency; {@code null} passes through. */
    private static BigDecimal sales(MarkedUpPrice price, Currency from, Currency to, CurrencyGateway converter) {
        return price == null ? null : convert(price.sales(), from, to, converter);
    }

    private static BigDecimal convert(Money money, Currency from, Currency to, CurrencyGateway converter) {
        return money == null ? null : converter.convert(money.amount(), from, to);
    }
}
