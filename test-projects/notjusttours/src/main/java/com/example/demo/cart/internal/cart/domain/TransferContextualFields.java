package com.example.demo.cart.internal.cart.domain;
import com.example.demo.cart.TransferWay;

import com.example.demo.cart.BookingFields;
import com.example.demo.cart.PickupSnapshot;
import com.example.demo.cart.TransferBreakdown;
import com.example.demo.geography.LocationType;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Generates the built-in, place-specific logistics fields for a transfer booking from each leg's frozen start /
 * target {@link LocationType} — the operational info the driver / ops need that a generic form can't ask for: flight
 * details when a leg touches an <strong>airport</strong>, and the client's room number when a leg starts at a
 * <strong>hotel</strong> (so ops can phone them if they can't be found). All fields are collected once per booking
 * (main traveller); the customer fills them like any other {@link BookingFields.Field}.
 *
 * <p>Rules, per leg (an overlapping field is emitted once — e.g. a hotel→airport leg needs a single room number):
 * <ul>
 *   <li><b>start = AIRPORT</b> → flight departure airport, flight number, estimated arrival time.</li>
 *   <li><b>target = AIRPORT</b> → destination airport, flight number, room number, estimated takeoff time, wished
 *       hotel pickup time.</li>
 *   <li><b>start = HOTEL</b> → room number.</li>
 * </ul>
 *
 * <p>The three <em>time</em> fields are seeded from the leg's own schedule (see {@link #seedFrom}) — editable
 * defaults, chosen to land inside the windows {@link TransferContextualTimeRules} enforces. The fields only the
 * guest can answer (flight numbers, airports, room number) stay empty, so the booking is still incomplete until
 * they are filled and a seeded value never reaches ops pretending to be an answer.
 *
 * <p>Field ids are <strong>deterministic</strong> (derived from the leg index + field code) so they are stable across
 * the seed → fill round trip; labels are leg-prefixed ("Outbound — Flight number"), and the code carries the leg so
 * the storefront can group the per-leg logistics apart from the general fields. Pure domain — no persistence, no I/O.
 */
public final class TransferContextualFields {

    /** Contextual fields sort after the general (admin-managed) fields, which use small sort orders. */
    private static final int SORT_BASE = 1000;
    private static final int SORT_PER_LEG = 100;

    private TransferContextualFields() {
    }

    /**
     * Build the contextual fields for a whole journey (one leg one-way, two round trip), in leg order. Legs without an
     * airport/hotel endpoint contribute nothing. Returns empty (never null) when no leg triggers a field.
     */
    public static List<BookingFields.Field> forWays(List<TransferWay> ways) {
        List<BookingFields.Field> fields = new ArrayList<>();
        if (ways == null) {
            return fields;
        }
        for (int i = 0; i < ways.size(); i++) {
            fields.addAll(forLeg(i, ways.get(i)));
        }
        return fields;
    }

    /** The contextual fields triggered by a single leg's endpoints, de-duplicated by code (first occurrence wins). */
    private static List<BookingFields.Field> forLeg(int legIndex, TransferWay way) {
        LocationType start = typeOf(way.pickup());
        LocationType target = typeOf(way.dropoff());

        // Preserve declaration order while dropping a field code that a leg triggers twice (start-hotel + target-airport
        // both ask for the room number).
        Map<String, Kind> triggered = new LinkedHashMap<>();
        if (start == LocationType.AIRPORT) {
            put(triggered, Kind.FLIGHT_DEPARTURE_AIRPORT, Kind.FLIGHT_NUMBER, Kind.FLIGHT_ARRIVAL_TIME);
        }
        if (target == LocationType.AIRPORT) {
            put(triggered, Kind.DESTINATION_AIRPORT, Kind.FLIGHT_NUMBER, Kind.ROOM_NUMBER, Kind.FLIGHT_TAKEOFF_TIME,
                    Kind.HOTEL_PICKUP_TIME);
        }
        if (start == LocationType.HOTEL) {
            put(triggered, Kind.ROOM_NUMBER);
        }

        List<BookingFields.Field> fields = new ArrayList<>();
        int order = 0;
        for (Kind kind : triggered.values()) {
            fields.add(toField(legIndex, way, kind, SORT_BASE + legIndex * SORT_PER_LEG + order));
            order++;
        }
        return fields;
    }

    private static void put(Map<String, Kind> into, Kind... kinds) {
        for (Kind kind : kinds) {
            into.putIfAbsent(kind.suffix, kind);
        }
    }

    private static LocationType typeOf(PickupSnapshot place) {
        return place == null ? null : place.type();
    }

    /** Freeze one contextual field for a leg: deterministic id from {@code transfer.leg{i}.{suffix}}, leg-prefixed label. */
    private static BookingFields.Field toField(int legIndex, TransferWay way, Kind kind, int sortOrder) {
        String code = "transfer.leg" + legIndex + "." + kind.suffix;
        UUID id = UUID.nameUUIDFromBytes(code.getBytes(StandardCharsets.UTF_8));
        Translated<String> label = legPrefixed(way.leg(), kind.label);
        Translated<String> placeholder = kind.placeholder == null ? null : new Translated<>(kind.placeholder);
        Translated<String> helpText = kind.helpText == null ? null : new Translated<>(kind.helpText);
        // Scope PER_BOOKING (main traveller), one slot, seeded from the leg's own schedule where that is derivable.
        return BookingFields.Field.empty(id, code, kind.type, label, placeholder, helpText, List.of(), kind.required,
                BookingFields.Scope.PER_BOOKING, sortOrder, 1, seedFrom(kind, way));
    }

    /**
     * The editable default for a time field, derived from the leg's own service moment
     * ({@link TransferWay#date()} + {@link TransferWay#time()}) — the only schedule known at add-to-cart. The
     * three seeds are chosen so the item is <strong>valid the moment it is added</strong>, i.e. inside the
     * windows {@link TransferContextualTimeRules} enforces:
     *
     * <ul>
     *   <li><b>arrival</b> — the service moment itself: an airport pickup is scheduled for when the guest lands.</li>
     *   <li><b>takeoff</b> — the service moment plus {@value TransferContextualTimeRules#MAX_HOURS_AFTER_SERVICE}
     *       hours, the platform's own maximum lead time and the latest the rules allow. It must also be strictly
     *       after the wished pickup below, so it cannot simply repeat the service moment.</li>
     *   <li><b>wished pickup</b> — the service moment: what the guest wants defaults to what was scheduled.</li>
     * </ul>
     *
     * <p>Everything else (flight numbers, airports, room number) stays empty: those are facts only the guest
     * knows, and a seeded guess would reach ops looking like an answer. Null when the leg froze no date or time.
     */
    private static String seedFrom(Kind kind, TransferWay way) {
        if (way.date() == null || way.time() == null) {
            return null;
        }
        LocalDateTime service = LocalDateTime.of(way.date(), way.time());
        return switch (kind) {
            case FLIGHT_ARRIVAL_TIME, HOTEL_PICKUP_TIME -> service.toString();
            case FLIGHT_TAKEOFF_TIME ->
                    service.plusHours(TransferContextualTimeRules.MAX_HOURS_AFTER_SERVICE).toString();
            default -> null;
        };
    }

    /** Compose "{leg} — {base}" per language, keeping the base's languages (English fallback always present). */
    private static Translated<String> legPrefixed(TransferBreakdown.Leg leg, Map<Language, String> base) {
        Map<Language, String> legName = LEG_NAMES.getOrDefault(leg, LEG_NAMES.get(TransferBreakdown.Leg.OUTBOUND));
        Map<Language, String> combined = new EnumMap<>(Language.class);
        for (Map.Entry<Language, String> entry : base.entrySet()) {
            String prefix = legName.getOrDefault(entry.getKey(), legName.get(Language.ENGLISH));
            combined.put(entry.getKey(), prefix + " — " + entry.getValue());
        }
        return new Translated<>(combined);
    }

    private static Map<Language, String> tr(String en, String de, String ru) {
        Map<Language, String> map = new EnumMap<>(Language.class);
        map.put(Language.ENGLISH, en);
        map.put(Language.GERMAN, de);
        map.put(Language.RUSSIAN, ru);
        return map;
    }

    private static final Map<TransferBreakdown.Leg, Map<Language, String>> LEG_NAMES = Map.of(
            TransferBreakdown.Leg.OUTBOUND, tr("Outbound", "Hinfahrt", "Туда"),
            TransferBreakdown.Leg.RETURN, tr("Return", "Rückfahrt", "Обратно"));

    /**
     * One built-in contextual field kind: its code suffix, input type, whether it is required, and the translated
     * label / placeholder / help hints (English + the two largest markets; other languages fall back to English).
     */
    private enum Kind {
        FLIGHT_DEPARTURE_AIRPORT("flight_departure_airport", BookingFields.FieldType.TEXT, true,
                tr("Flight departure airport", "Abflughafen", "Аэропорт вылета"),
                tr("e.g. Moscow (SVO)", "z. B. Moskau (SVO)", "напр. Москва (SVO)"),
                tr("The airport your flight departs from", "Der Flughafen, von dem Ihr Flug abfliegt",
                        "Аэропорт, из которого вылетает ваш рейс")),
        DESTINATION_AIRPORT("destination_airport", BookingFields.FieldType.TEXT, true,
                tr("Destination airport", "Zielflughafen", "Аэропорт назначения"),
                tr("e.g. Antalya (AYT)", "z. B. Antalya (AYT)", "напр. Анталья (AYT)"),
                null),
        FLIGHT_NUMBER("flight_number", BookingFields.FieldType.TEXT, true,
                tr("Flight number", "Flugnummer", "Номер рейса"),
                tr("e.g. SU 2134", "z. B. SU 2134", "напр. SU 2134"),
                tr("So we can track your flight for delays", "Damit wir Ihren Flug auf Verspätungen prüfen können",
                        "Чтобы мы могли отслеживать задержку рейса")),
        ROOM_NUMBER("room_number", BookingFields.FieldType.TEXT, true,
                tr("Hotel room number", "Zimmernummer", "Номер комнаты"),
                tr("e.g. 214", "z. B. 214", "напр. 214"),
                tr("So the driver can reach you at the hotel if needed",
                        "Damit der Fahrer Sie im Hotel erreichen kann",
                        "Чтобы водитель мог найти вас в отеле")),
        FLIGHT_ARRIVAL_TIME("flight_arrival_time", BookingFields.FieldType.DATETIME, true,
                tr("Estimated arrival time", "Voraussichtliche Ankunftszeit", "Ориентировочное время прибытия"),
                null,
                tr("When your flight is scheduled to land", "Wann Ihr Flug planmäßig landet",
                        "Когда ваш рейс должен приземлиться")),
        FLIGHT_TAKEOFF_TIME("flight_takeoff_time", BookingFields.FieldType.DATETIME, true,
                tr("Estimated takeoff time", "Voraussichtliche Abflugzeit", "Ориентировочное время вылета"),
                null,
                tr("When your flight is scheduled to depart", "Wann Ihr Flug planmäßig abfliegt",
                        "Когда ваш рейс должен вылететь")),
        HOTEL_PICKUP_TIME("hotel_pickup_time", BookingFields.FieldType.DATETIME, true,
                tr("Wished hotel pickup time", "Gewünschte Abholzeit am Hotel", "Желаемое время выезда из отеля"),
                null,
                tr("When you would like to be picked up from the hotel",
                        "Wann Sie am Hotel abgeholt werden möchten",
                        "Когда вы хотели бы выехать из отеля"));

        private final String suffix;
        private final BookingFields.FieldType type;
        private final boolean required;
        private final Map<Language, String> label;
        private final Map<Language, String> placeholder;
        private final Map<Language, String> helpText;

        Kind(String suffix, BookingFields.FieldType type, boolean required, Map<Language, String> label,
                Map<Language, String> placeholder, Map<Language, String> helpText) {
            this.suffix = suffix;
            this.type = type;
            this.required = required;
            this.label = label;
            this.placeholder = placeholder;
            this.helpText = helpText;
        }
    }
}
