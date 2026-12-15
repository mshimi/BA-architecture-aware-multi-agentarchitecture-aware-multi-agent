package com.example.demo.fulfilment.internal.queries.voucher;

import com.example.demo.fulfilment.internal.external.ContentGateway;
import com.example.demo.fulfilment.internal.queries.customer.BookingView;
import com.example.demo.fulfilment.internal.queries.voucher.VoucherLabels.Key;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Turns the customer's read model into a finished {@link VoucherDocument}.
 *
 * <p>Everything language-shaped happens here and nowhere downstream: labels resolved, {@link Translated} values
 * picked, dates and money formatted for the reader's locale. What comes out is text.
 *
 * <p>The four booking shapes are not four branches in a template — they are different {@link
 * VoucherDocument.Panel} lists. An excursion contributes a pickup panel or a meeting-point panel; a transfer
 * contributes one panel per ride. The renderer cannot tell them apart, which is the point.
 */
@Component("fulfilmentVoucherModelMapper")
public class VoucherModelMapper {

    private final ZoneId zone;

    VoucherModelMapper(java.time.Clock clock) {
        this.zone = clock.getZone();
    }

    public VoucherDocument toDocument(BookingView booking, Language language, ContentGateway.CompanyDetails company,
            Instant now) {
        VoucherCopy copy = VoucherLabels.in(language);
        Locale locale = Locale.forLanguageTag(language.locale());
        boolean cancelled = booking.status() == BookingView.Status.CANCELLED;

        return new VoucherDocument(
                booking.reference(),
                heading(booking, copy, language),
                statusLabel(booking.status(), copy),
                !cancelled,
                cancelled ? copy.t(Key.DOC_CANCELLED_BANNER) : null,
                whenWhere(booking, locale),
                partyLine(party(booking), copy),
                titles(copy),
                facts(booking, copy, locale),
                panels(booking, copy, language, locale),
                travellers(booking, copy, language),
                payment(booking, copy, locale),
                cancellationNote(booking, copy, locale),
                company(company, copy, language),
                copy.t(Key.DOC_GENERATED, date(now.atZone(zone).toLocalDate(), locale)));
    }

    // ── the head of the document ────────────────────────────────────────────────────────────────────

    private static String heading(BookingView booking, VoucherCopy copy, Language language) {
        if (booking instanceof BookingView.ExcursionBookingView excursion) {
            return text(excursion.excursion().title(), language);
        }
        BookingView.TransferBookingView transfer = (BookingView.TransferBookingView) booking;
        return copy.t(transfer.kind() == BookingView.TransferKind.ROUND_TRIP
                ? Key.TRANSFER_ROUND
                : Key.TRANSFER_ONE_WAY);
    }

    private static String statusLabel(BookingView.Status status, VoucherCopy copy) {
        return copy.t(switch (status) {
            case CONFIRMED -> Key.STATUS_CONFIRMED;
            case COMPLETED -> Key.STATUS_COMPLETED;
            case CANCELLED -> Key.STATUS_CANCELLED;
        });
    }

    /**
     * The one-line "when and where", built exactly as the booking page builds it: a transfer takes its first
     * standing ride, an excursion its own date and departure, falling back to the free-text slot.
     */
    private String whenWhere(BookingView booking, Locale locale) {
        if (booking instanceof BookingView.ExcursionBookingView excursion) {
            String clock = excursion.departureAt() != null
                    ? time(excursion.departureAt().toLocalTime(), locale)
                    : blankToNull(excursion.timeSlot());
            return join(date(excursion.date(), locale), clock);
        }
        BookingView.TransferBookingView transfer = (BookingView.TransferBookingView) booking;
        return transfer.rides().stream()
                .filter(ride -> ride.status() != BookingView.Status.CANCELLED)
                .findFirst()
                .map(ride -> join(date(ride.date(), locale), time(ride.pickupTime(), locale)))
                .orElse(null);
    }

    private static VoucherDocument.Titles titles(VoucherCopy copy) {
        return new VoucherDocument.Titles(
                copy.t(Key.WHEN_TITLE),
                copy.t(Key.PARTY_TITLE),
                copy.t(Key.MONEY_TITLE),
                copy.t(Key.HELP_TITLE),
                copy.t(Key.HELP_QUOTE_REFERENCE),
                copy.t(Key.PASS_INSTRUCTION));
    }

    // ── facts ───────────────────────────────────────────────────────────────────────────────────────

    private static List<VoucherDocument.Line> facts(BookingView booking, VoucherCopy copy, Locale locale) {
        List<VoucherDocument.Line> lines = new ArrayList<>();
        if (booking instanceof BookingView.ExcursionBookingView excursion) {
            // The slot only earns a row when it is prose ("Morning"); a clock is already in the when-and-where.
            if (notBlank(excursion.timeSlot()) && !excursion.timeSlot().matches("\\d{1,2}:\\d{2}")) {
                lines.add(new VoucherDocument.Line(copy.t(Key.WHEN_TIME_SLOT), excursion.timeSlot()));
            }
            String duration = duration(excursion.excursion().durationMinutes(), copy);
            if (duration != null) {
                lines.add(new VoucherDocument.Line(copy.t(Key.WHEN_DURATION), duration));
            }
            lines.add(new VoucherDocument.Line(copy.t(Key.WHEN_TRAVELLERS), partyLine(excursion.party(), copy)));
            lines.add(new VoucherDocument.Line(copy.t(Key.WHEN_TOUR_TYPE),
                    copy.t(excursion.excursion().kind() == BookingView.ExcursionKind.PRIVATE
                            ? Key.TOUR_PRIVATE : Key.TOUR_SHARED)));
        } else {
            lines.add(new VoucherDocument.Line(copy.t(Key.WHEN_TRAVELLERS), partyLine(party(booking), copy)));
        }
        return List.copyOf(lines);
    }

    private static String duration(Integer minutes, VoucherCopy copy) {
        if (minutes == null || minutes <= 0) {
            return null;
        }
        int hours = minutes / 60;
        int rest = minutes % 60;
        if (hours == 0) {
            return copy.t(Key.DURATION_M, rest);
        }
        return rest == 0 ? copy.t(Key.DURATION_H, hours) : copy.t(Key.DURATION_HM, hours, rest);
    }

    // ── panels ──────────────────────────────────────────────────────────────────────────────────────

    private List<VoucherDocument.Panel> panels(BookingView booking, VoucherCopy copy, Language language,
            Locale locale) {
        if (booking instanceof BookingView.ExcursionBookingView excursion) {
            return excursionPanels(excursion, copy, language, locale);
        }
        BookingView.TransferBookingView transfer = (BookingView.TransferBookingView) booking;
        List<VoucherDocument.Panel> panels = new ArrayList<>();
        for (BookingView.RideView ride : transfer.rides()) {
            panels.add(ridePanel(ride, copy, language, locale));
        }
        return List.copyOf(panels);
    }

    /**
     * A standing pickup, a cancelled one, or none — and the meeting point whenever the customer has to make
     * their own way. A cancelled pickup keeps its panel: "your trip is unaffected" is the sentence that stops a
     * customer waiting in a hotel lobby for a car that is not coming.
     */
    private List<VoucherDocument.Panel> excursionPanels(BookingView.ExcursionBookingView excursion,
            VoucherCopy copy, Language language, Locale locale) {
        List<VoucherDocument.Panel> panels = new ArrayList<>();
        BookingView.PickupView pickup = excursion.pickup();
        boolean standingPickup = pickup != null && pickup.status() == BookingView.PickupStatus.INCLUDED;

        if (standingPickup) {
            List<VoucherDocument.Line> lines = new ArrayList<>();
            boolean announced = pickup.timeAnnounced() && pickup.time() != null;
            if (announced) {
                lines.add(new VoucherDocument.Line(copy.t(Key.PICKUP_TITLE), time(pickup.time(), locale)));
            } else if (pickup.time() != null) {
                lines.add(new VoucherDocument.Line(copy.t(Key.PICKUP_TITLE),
                        copy.t(Key.PICKUP_ESTIMATE, time(pickup.time(), locale))));
            }
            lines.add(new VoucherDocument.Line(copy.t(Key.ROUTE_FROM), text(pickup.location(), language)));

            List<String> notes = new ArrayList<>();
            if (!announced) {
                notes.add(copy.t(Key.PICKUP_PENDING_BODY));
            }
            if (pickup.price() != null) {
                notes.add(copy.t(Key.PICKUP_INCLUDED, money(pickup.price(), locale)));
            }
            panels.add(new VoucherDocument.Panel(copy.t(Key.PICKUP_TITLE),
                    copy.t(announced ? Key.STATUS_CONFIRMED : Key.PICKUP_PENDING), announced,
                    List.copyOf(lines), List.copyOf(notes)));
        } else if (pickup != null) {
            panels.add(new VoucherDocument.Panel(copy.t(Key.PICKUP_CANCELLED_TITLE), null, false,
                    List.of(), List.of(copy.t(Key.PICKUP_CANCELLED_BODY))));
        }

        BookingView.MeetingPointView meeting = excursion.excursion().meetingPoint();
        if (meeting != null) {
            List<VoucherDocument.Line> lines = new ArrayList<>();
            lines.add(new VoucherDocument.Line(copy.t(Key.MEETING_TITLE), text(meeting.description(), language)));
            if (notBlank(meeting.address())) {
                lines.add(new VoucherDocument.Line(copy.t(Key.ROUTE_TO), meeting.address()));
            }
            panels.add(new VoucherDocument.Panel(copy.t(Key.MEETING_TITLE), null, false,
                    List.copyOf(lines), List.of()));
        } else if (!standingPickup) {
            panels.add(new VoucherDocument.Panel(copy.t(Key.MEETING_TITLE), null, false,
                    List.of(), List.of(copy.t(Key.MEETING_TBD))));
        }
        return List.copyOf(panels);
    }

    private VoucherDocument.Panel ridePanel(BookingView.RideView ride, VoucherCopy copy, Language language,
            Locale locale) {
        List<VoucherDocument.Line> lines = new ArrayList<>();
        lines.add(new VoucherDocument.Line(copy.t(Key.ROUTE_FROM), place(ride.from(), language)));
        lines.add(new VoucherDocument.Line(copy.t(Key.ROUTE_TO), place(ride.to(), language)));
        lines.add(new VoucherDocument.Line(copy.t(Key.WHEN_TITLE),
                ride.pickupTime() == null
                        ? join(date(ride.date(), locale), copy.t(Key.PICKUP_PENDING))
                        : join(date(ride.date(), locale), time(ride.pickupTime(), locale))));

        if (ride.vehicle() != null) {
            lines.add(new VoucherDocument.Line(copy.t(Key.VEHICLE_TITLE), vehicle(ride.vehicle(), copy)));
        }
        if (ride.flight() != null) {
            lines.add(new VoucherDocument.Line(copy.t(Key.FLIGHT_TITLE), flight(ride.flight(), copy, locale)));
        }
        if (notBlank(ride.roomNumber())) {
            lines.add(new VoucherDocument.Line(copy.t(Key.PICKUP_TITLE), ride.roomNumber()));
        }

        List<String> notes = new ArrayList<>();
        String features = features(ride.vehicle(), copy);
        if (features != null) {
            notes.add(features);
        }

        boolean standing = ride.status() != BookingView.Status.CANCELLED;
        return new VoucherDocument.Panel(
                copy.t(ride.direction() == BookingView.RideDirection.RETURN ? Key.LEG_RETURN : Key.LEG_PICKUP),
                statusLabel(ride.status(), copy),
                standing && ride.pickupTime() != null,
                List.copyOf(lines), List.copyOf(notes));
    }

    private static String vehicle(BookingView.VehicleView vehicle, VoucherCopy copy) {
        String name = join(vehicle.category(), join(vehicle.make(), vehicle.model(), " "));
        return vehicle.maxPax() == null ? name : join(name, copy.t(Key.VEHICLE_UP_TO, vehicle.maxPax()));
    }

    private static String features(BookingView.VehicleView vehicle, VoucherCopy copy) {
        if (vehicle == null || vehicle.features() == null) {
            return null;
        }
        BookingView.FeaturesView f = vehicle.features();
        List<String> on = new ArrayList<>();
        if (f.airConditioning()) {
            on.add(copy.t(Key.FEATURE_AC));
        }
        if (f.wifi()) {
            on.add(copy.t(Key.FEATURE_WIFI));
        }
        if (f.childSeat()) {
            on.add(copy.t(Key.FEATURE_CHILD_SEAT));
        }
        if (f.wheelchairAccessible()) {
            on.add(copy.t(Key.FEATURE_ACCESSIBLE));
        }
        return on.isEmpty() ? null : String.join(" · ", on);
    }

    /** The flight, branched on which end of the drive the airport is — the other half's fields are always null. */
    private static String flight(BookingView.FlightView flight, VoucherCopy copy, Locale locale) {
        String number = copy.t(Key.FLIGHT_NUMBER, flight.flightNumber());
        if (flight.kind() == BookingView.FlightKind.ARRIVAL) {
            return join(number,
                    join(notBlank(flight.departureAirport())
                                    ? copy.t(Key.FLIGHT_FROM_AIRPORT, flight.departureAirport()) : null,
                            flight.arrivalTime() == null ? null
                                    : copy.t(Key.FLIGHT_LANDS, time(flight.arrivalTime().toLocalTime(), locale))));
        }
        return join(number,
                join(notBlank(flight.destinationAirport())
                                ? copy.t(Key.FLIGHT_TO_AIRPORT, flight.destinationAirport()) : null,
                        flight.takeoffTime() == null ? null
                                : copy.t(Key.FLIGHT_TAKES_OFF, time(flight.takeoffTime().toLocalTime(), locale))));
    }

    // ── travellers ──────────────────────────────────────────────────────────────────────────────────

    /**
     * The checkout answers, grouped as the booking page groups them: the per-trip questions under one heading,
     * then one group per traveller slot. A transfer has no booking-level answers — each ride carries its own —
     * so a round trip contributes two sets, each prefixed with its leg.
     */
    private static List<VoucherDocument.Group> travellers(BookingView booking, VoucherCopy copy,
            Language language) {
        if (booking instanceof BookingView.ExcursionBookingView excursion) {
            return groups(excursion.details(), excursion.party(), copy, language, null);
        }
        BookingView.TransferBookingView transfer = (BookingView.TransferBookingView) booking;
        List<VoucherDocument.Group> all = new ArrayList<>();
        for (BookingView.RideView ride : transfer.rides()) {
            String leg = copy.t(ride.direction() == BookingView.RideDirection.RETURN
                    ? Key.LEG_RETURN : Key.LEG_PICKUP);
            all.addAll(groups(ride.details(), transfer.party(), copy, language,
                    transfer.rides().size() > 1 ? leg : null));
        }
        return List.copyOf(all);
    }

    private static List<VoucherDocument.Group> groups(BookingView.TravellerDetailsView details,
            BookingView.PartyView party, VoucherCopy copy, Language language, String prefix) {
        if (details == null || details.fields().isEmpty()) {
            return List.of();
        }
        List<VoucherDocument.Group> groups = new ArrayList<>();

        List<VoucherDocument.Line> perTrip = new ArrayList<>();
        for (BookingView.FieldView field : details.fields()) {
            if (field.scope() == BookingView.AnswerScope.PER_TRIP) {
                perTrip.add(new VoucherDocument.Line(text(field.label(), language), answer(field, 0)));
            }
        }
        if (!perTrip.isEmpty()) {
            groups.add(new VoucherDocument.Group(
                    title(prefix, copy.t(Key.PARTY_BOOKING_CONTACT)), List.copyOf(perTrip)));
        }

        int slots = slots(party);
        for (int slot = 0; slot < slots; slot++) {
            List<VoucherDocument.Line> lines = new ArrayList<>();
            for (BookingView.FieldView field : details.fields()) {
                if (field.scope() == BookingView.AnswerScope.PER_TRAVELLER) {
                    lines.add(new VoucherDocument.Line(text(field.label(), language), answer(field, slot)));
                }
            }
            if (!lines.isEmpty()) {
                groups.add(new VoucherDocument.Group(
                        title(prefix, travellerName(slot, party, copy)), List.copyOf(lines)));
            }
        }
        return groups;
    }

    /** Slots run adults first, then children — the order {@code participantIndex} counts in. */
    private static String travellerName(int slot, BookingView.PartyView party, VoucherCopy copy) {
        int adults = party == null ? 1 : party.adults();
        if (slot == 0) {
            return copy.t(Key.PARTY_LEAD);
        }
        if (slot < adults) {
            return copy.t(Key.PARTY_ADULT, slot + 1);
        }
        int childIndex = slot - adults;
        String label = copy.t(Key.PARTY_CHILD, childIndex + 1);
        List<Integer> ages = party == null ? List.of() : party.childAges();
        return childIndex < ages.size() ? copy.t(Key.PARTY_CHILD_AGE, label, ages.get(childIndex)) : label;
    }

    private static int slots(BookingView.PartyView party) {
        return party == null ? 1 : party.adults() + party.childAges().size();
    }

    private static String answer(BookingView.FieldView field, int slot) {
        return field.answers().stream()
                .filter(a -> a.participantIndex() == slot)
                .map(BookingView.AnswerView::value)
                .filter(VoucherModelMapper::notBlank)
                .findFirst()
                .orElse(null);
    }

    private static String title(String prefix, String name) {
        return prefix == null ? name : prefix + " · " + name;
    }

    // ── money ───────────────────────────────────────────────────────────────────────────────────────

    private static List<VoucherDocument.Line> payment(BookingView booking, VoucherCopy copy, Locale locale) {
        List<VoucherDocument.Line> lines = new ArrayList<>();
        if (booking.payment() != null && booking.payment().paid() != null) {
            lines.add(new VoucherDocument.Line(copy.t(Key.MONEY_PAID), money(booking.payment().paid(), locale)));
        }
        if (booking.bookedAt() != null) {
            lines.add(new VoucherDocument.Line(copy.t(Key.MONEY_PAID_ON),
                    DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale)
                            .format(booking.bookedAt().atZone(ZoneId.systemDefault()).toLocalDate())));
        }
        return List.copyOf(lines);
    }

    /**
     * Either the standing free-cancellation deadline, or — once cancelled — what happened and what came back.
     * The <em>reason</em> is deliberately absent: the read model sends it as an enum name because the storefront
     * owns that wording, and a second copy of those sentences here would be free to drift.
     */
    private static String cancellationNote(BookingView booking, VoucherCopy copy, Locale locale) {
        BookingView.CancelledView cancelled = booking.cancelled();
        if (cancelled != null) {
            String when = cancelled.at() == null ? null
                    : DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale)
                            .format(cancelled.at().atZone(ZoneId.systemDefault()).toLocalDate());
            String outcome = refunded(booking) == null
                    ? copy.t(Key.CANCELLED_NO_REFUND)
                    : copy.t(Key.CANCELLED_REFUND, money(refunded(booking), locale));
            return when == null ? outcome : copy.t(Key.CANCELLED_ON, when) + " · " + outcome;
        }
        BookingView.CancellationOptionView option = booking.cancellation();
        if (option != null && option.freeCancellationUntil() != null) {
            return copy.t(Key.CANCEL_FREE_UNTIL, dateTime(option.freeCancellationUntil(), locale));
        }
        return null;
    }

    private static BookingView.MoneyView refunded(BookingView booking) {
        if (booking.payment() == null || booking.payment().refunds().isEmpty()) {
            return null;
        }
        return booking.payment().refunds().stream()
                .map(BookingView.RefundView::amount)
                .filter(m -> m != null && m.amount() != null && m.amount().compareTo(BigDecimal.ZERO) > 0)
                .findFirst()
                .orElse(null);
    }

    // ── company ─────────────────────────────────────────────────────────────────────────────────────

    private static VoucherDocument.Company company(ContentGateway.CompanyDetails company, VoucherCopy copy,
            Language language) {
        List<String> imprint = new ArrayList<>();
        imprint.add(String.join(" · ", stripNulls(company.legalName(), text(company.street(), language),
                join(company.postalCode(), text(company.city(), language), " "),
                text(company.country(), language))));

        // Omitted entirely when the company page still holds the shipped placeholders: a fake register number on
        // a document a customer hands to a supplier is worse than no register number.
        if (company.registrationConfirmed()) {
            imprint.add(String.join(" · ", stripNulls(
                    copy.t(Key.IMPRINT_COURT) + ": " + text(company.court(), language),
                    copy.t(Key.IMPRINT_REG_NUMBER) + ": " + company.registrationNumber(),
                    copy.t(Key.IMPRINT_DIRECTOR) + ": " + company.managingDirector(),
                    copy.t(Key.IMPRINT_VAT) + ": " + company.vatId())));
        }

        // The emergency line comes first and is the only contact row that carries a label, so it reads as the one
        // to use when something has gone wrong rather than as another way to send an enquiry. The contact page
        // promises it is here; this is where that promise is kept.
        List<VoucherDocument.Line> contact = new ArrayList<>();
        if (notBlank(company.phone())) {
            contact.add(new VoucherDocument.Line(copy.t(Key.HELP_EMERGENCY),
                    join(company.phone(), copy.t(Key.HELP_IN_APP_CHAT))));
        }
        if (notBlank(company.supportEmail())) {
            contact.add(new VoucherDocument.Line("", company.supportEmail()));
        }
        return new VoucherDocument.Company(company.tradingName(), List.copyOf(imprint), List.copyOf(contact));
    }

    // ── formatting ──────────────────────────────────────────────────────────────────────────────────

    private static BookingView.PartyView party(BookingView booking) {
        return booking instanceof BookingView.ExcursionBookingView excursion
                ? excursion.party()
                : ((BookingView.TransferBookingView) booking).party();
    }

    private static String partyLine(BookingView.PartyView party, VoucherCopy copy) {
        if (party == null) {
            return null;
        }
        List<String> parts = new ArrayList<>();
        if (party.adults() > 0) {
            parts.add(copy.t(party.adults() == 1 ? Key.PARTY_ADULTS_ONE : Key.PARTY_ADULTS_OTHER, party.adults()));
        }
        int children = party.childAges().size();
        if (children > 0) {
            parts.add(copy.t(children == 1 ? Key.PARTY_CHILDREN_ONE : Key.PARTY_CHILDREN_OTHER, children));
        }
        return parts.isEmpty() ? null : String.join(" · ", parts);
    }

    private static String money(BookingView.MoneyView amount, Locale locale) {
        if (amount == null || amount.amount() == null) {
            return null;
        }
        String symbol;
        try {
            symbol = Currency.getInstance(amount.currency()).getSymbol(locale);
        } catch (IllegalArgumentException unknownCode) {
            symbol = amount.currency();
        }
        return symbol + " " + amount.amount().setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    private static String date(LocalDate date, Locale locale) {
        return date == null ? null
                : DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(date);
    }

    private static String time(LocalTime time, Locale locale) {
        return time == null ? null
                : DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(time);
    }

    private static String dateTime(LocalDateTime moment, Locale locale) {
        return moment == null ? null
                : DateTimeFormatter.ofLocalizedDateTime(FormatStyle.LONG, FormatStyle.SHORT)
                        .withLocale(locale).format(moment);
    }

    private static String place(BookingView.PlaceView place, Language language) {
        return place == null ? null : text(place.name(), language);
    }

    private static String text(Translated<String> translated, Language language) {
        if (translated == null || translated.raw().isEmpty()) {
            return null;
        }
        return translated.get(language);
    }

    private static String join(String left, String right) {
        return join(left, right, " · ");
    }

    private static String join(String left, String right, String separator) {
        if (!notBlank(left)) {
            return notBlank(right) ? right : null;
        }
        return notBlank(right) ? left + separator + right : left;
    }

    private static List<String> stripNulls(String... values) {
        List<String> kept = new ArrayList<>();
        for (String value : values) {
            if (notBlank(value)) {
                kept.add(value);
            }
        }
        return kept;
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    private static String blankToNull(String value) {
        return notBlank(value) ? value : null;
    }
}
