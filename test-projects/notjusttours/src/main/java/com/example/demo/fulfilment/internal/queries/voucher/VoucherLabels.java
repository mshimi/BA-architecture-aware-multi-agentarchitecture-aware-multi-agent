package com.example.demo.fulfilment.internal.queries.voucher;

import static com.example.demo.shared.domain.i18n.Translations.of;
import static com.example.demo.shared.domain.i18n.Translations.same;

import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.EnumMap;
import java.util.Map;

/**
 * Every word the travel voucher prints that is not data, in all twelve storefront languages.
 *
 * <p><strong>Why this exists in the backend at all.</strong> The equivalent strings live in the storefront's
 * message catalogue, and duplicating them is a real cost. It is paid deliberately: the same renderer produces the
 * customer's download and the PDF attached to the booking-confirmation mail, and the mail has no browser to borrow
 * a catalogue from. The alternative — rendering the document in the frontend — would leave the mail unable to
 * attach it.
 *
 * <p><strong>Not admin-editable</strong>, unlike the mail templates. A mail with a broken placeholder is an
 * embarrassment; a voucher with one is handed to a driver at a kerb by a customer who cannot fix it, and there is
 * no plain-text part to fall back to.
 *
 * <p>The wording is taken from the storefront's own keys rather than invented, so the page and the document say
 * the same thing. Section methods keep each static initialiser small and the diffs reviewable.
 *
 * <p>One deliberate omission: the <em>reason</em> a booking was cancelled. The read model sends it as an enum name
 * precisely because the storefront owns that wording, and reproducing those ten sentences here would create a
 * second catalogue of the same copy, free to drift. The document states the fact and the money instead.
 */
public final class VoucherLabels {

    /** Every label the document can print. */
    public enum Key {
        DOC_TITLE, DOC_REFERENCE, DOC_GENERATED, DOC_CANCELLED_BANNER,

        PASS_TITLE, PASS_INSTRUCTION,
        STATUS_CONFIRMED, STATUS_COMPLETED, STATUS_CANCELLED,

        WHEN_TITLE, WHEN_TIME_SLOT, WHEN_DURATION, WHEN_TRAVELLERS, WHEN_TOUR_TYPE,
        DURATION_H, DURATION_M, DURATION_HM, TOUR_PRIVATE, TOUR_SHARED,

        PICKUP_TITLE, PICKUP_PENDING, PICKUP_PENDING_BODY, PICKUP_ESTIMATE, PICKUP_INCLUDED,
        PICKUP_CANCELLED_TITLE, PICKUP_CANCELLED_BODY,
        MEETING_TITLE, MEETING_TBD,

        LEG_PICKUP, LEG_RETURN, TRANSFER_ROUND, TRANSFER_ONE_WAY,
        ROUTE_FROM, ROUTE_TO, VEHICLE_TITLE, VEHICLE_UP_TO,
        FEATURE_AC, FEATURE_WIFI, FEATURE_CHILD_SEAT, FEATURE_ACCESSIBLE,

        FLIGHT_TITLE, FLIGHT_NUMBER, FLIGHT_LANDS, FLIGHT_TAKES_OFF, FLIGHT_FROM_AIRPORT, FLIGHT_TO_AIRPORT,

        PARTY_TITLE, PARTY_BOOKING_CONTACT, PARTY_LEAD, PARTY_ADULT, PARTY_CHILD, PARTY_CHILD_AGE,
        PARTY_ADULTS_ONE, PARTY_ADULTS_OTHER, PARTY_CHILDREN_ONE, PARTY_CHILDREN_OTHER,

        MONEY_TITLE, MONEY_PAID, MONEY_PAID_ON,

        CANCEL_FREE_UNTIL, CANCELLED_ON, CANCELLED_REFUND, CANCELLED_NO_REFUND,

        HELP_TITLE, HELP_QUOTE_REFERENCE, HELP_EMERGENCY, HELP_IN_APP_CHAT,

        IMPRINT_COURT, IMPRINT_REG_NUMBER, IMPRINT_DIRECTOR, IMPRINT_VAT
    }

    private static final Map<Key, Translated<String>> COPY = build();

    private VoucherLabels() {
    }

    /** The copy bound to {@code language}. */
    public static VoucherCopy in(Language language) {
        return new VoucherCopy(language);
    }

    /** The raw label, English-fallen-back. Package-private: callers go through {@link VoucherCopy}. */
    static String text(Key key, Language language) {
        Translated<String> translated = COPY.get(key);
        if (translated == null) {
            throw new IllegalStateException("voucher: no copy registered for " + key);
        }
        return translated.get(language);
    }

    /** Visible for the test that walks every key in every language. */
    static Map<Key, Translated<String>> all() {
        return COPY;
    }

    private static Map<Key, Translated<String>> build() {
        Map<Key, Translated<String>> copy = new EnumMap<>(Key.class);
        document(copy);
        pass(copy);
        when(copy);
        pickup(copy);
        transfer(copy);
        flight(copy);
        party(copy);
        money(copy);
        cancellation(copy);
        help(copy);
        imprint(copy);
        return Map.copyOf(copy);
    }

    private static void document(Map<Key, Translated<String>> c) {
        c.put(Key.DOC_TITLE, of("Travel voucher", "Reisegutschein", "Ваучер", "Voucher di viaggio", "Reisvoucher",
                "Voucher podróżny", "Ваучер", "Bono de viaje", "Cestovní voucher", "Voucher de călătorie",
                "Utazási voucher", "Bon de voyage"));
        c.put(Key.DOC_REFERENCE, of("Booking reference", "Buchungsnummer", "Номер бронирования",
                "Codice prenotazione", "Boekingsnummer", "Numer rezerwacji", "Номер бронювання",
                "Referencia de reserva", "Číslo rezervace", "Referință rezervare", "Foglalási szám",
                "Référence de réservation"));
        c.put(Key.DOC_GENERATED, of("Generated {0}", "Erstellt am {0}", "Создано {0}", "Generato il {0}",
                "Gegenereerd op {0}", "Wygenerowano {0}", "Створено {0}", "Generado el {0}", "Vytvořeno {0}",
                "Generat la {0}", "Létrehozva: {0}", "Généré le {0}"));
        // No page label: the footer's indicator is numeric ("1 / 1"), because a CSS counter cannot be
        // interpolated into a translated sentence — and a numeral reads correctly in all twelve languages.
        c.put(Key.DOC_CANCELLED_BANNER, of("This booking was cancelled", "Diese Buchung wurde storniert",
                "Это бронирование отменено", "Questa prenotazione è stata annullata", "Deze boeking is geannuleerd",
                "Ta rezerwacja została anulowana", "Це бронювання скасовано", "Esta reserva ha sido cancelada",
                "Tato rezervace byla zrušena", "Această rezervare a fost anulată", "Ezt a foglalást lemondták",
                "Cette réservation a été annulée"));
    }

    private static void pass(Map<Key, Translated<String>> c) {
        c.put(Key.PASS_TITLE, of("Entry pass", "Zutrittsausweis", "Посадочный талон", "Pass d'ingresso",
                "Toegangsbewijs", "Karta wstępu", "Перепустка", "Pase de entrada", "Vstupenka", "Permis de acces",
                "Belépő", "Laissez-passer"));
        c.put(Key.PASS_INSTRUCTION, of("Show this to your guide or driver",
                "Zeigen Sie dies Ihrem Guide oder Fahrer", "Покажите это гиду или водителю",
                "Mostralo alla tua guida o all'autista", "Laat dit zien aan je gids of chauffeur",
                "Pokaż to swojemu przewodnikowi lub kierowcy", "Покажіть це вашому гіду або водію",
                "Muestra esto a tu guía o conductor", "Ukažte to svému průvodci nebo řidiči",
                "Arătați acest lucru ghidului sau șoferului",
                "Mutassa meg ezt az idegenvezetőnek vagy a sofőrnek", "Présentez ceci à votre guide ou chauffeur"));
        c.put(Key.STATUS_CONFIRMED, of("Confirmed", "Bestätigt", "Подтверждено", "Confermata", "Bevestigd",
                "Potwierdzona", "Підтверджено", "Confirmada", "Potvrzeno", "Confirmată", "Megerősítve",
                "Confirmée"));
        c.put(Key.STATUS_COMPLETED, of("Completed", "Abgeschlossen", "Завершено", "Completata", "Afgerond",
                "Zakończona", "Завершено", "Completada", "Dokončeno", "Finalizată", "Teljesítve", "Terminée"));
        c.put(Key.STATUS_CANCELLED, of("Cancelled", "Storniert", "Отменено", "Annullata", "Geannuleerd",
                "Anulowana", "Скасовано", "Cancelada", "Zrušeno", "Anulată", "Lemondva", "Annulée"));
    }

    private static void when(Map<Key, Translated<String>> c) {
        c.put(Key.WHEN_TITLE, of("When & where", "Wann & wo", "Когда и где", "Quando e dove", "Wanneer & waar",
                "Kiedy i gdzie", "Коли та де", "Cuándo y dónde", "Kdy a kde", "Când și unde", "Mikor és hol",
                "Quand et où"));
        c.put(Key.WHEN_TIME_SLOT, of("Time slot", "Zeitfenster", "Время", "Fascia oraria", "Tijdslot",
                "Przedział czasowy", "Час", "Franja horaria", "Časový úsek", "Interval orar", "Időpont",
                "Créneau horaire"));
        c.put(Key.WHEN_DURATION, of("Duration", "Dauer", "Продолжительность", "Durata", "Duur", "Czas trwania",
                "Тривалість", "Duración", "Délka", "Durată", "Időtartam", "Durée"));
        c.put(Key.WHEN_TRAVELLERS, of("Travellers", "Reisende", "Путешественники", "Viaggiatori", "Reizigers",
                "Podróżni", "Мандрівники", "Viajeros", "Cestující", "Călători", "Utasok", "Voyageurs"));
        c.put(Key.WHEN_TOUR_TYPE, of("Tour type", "Tour-Art", "Тип тура", "Tipo di tour", "Type tour",
                "Rodzaj wycieczki", "Тип туру", "Tipo de tour", "Typ výletu", "Tip de tur", "Túra típusa",
                "Type de visite"));
        c.put(Key.DURATION_H, of("~{0} h", "ca. {0} Std.", "~{0} ч", "~{0} h", "ca. {0} uur", "ok. {0} godz.",
                "~{0} год", "~{0} h", "~{0} h", "~{0} h", "kb. {0} óra", "~{0} h"));
        c.put(Key.DURATION_M, of("~{0} min", "ca. {0} Min.", "~{0} мин", "~{0} min", "ca. {0} min", "ok. {0} min",
                "~{0} хв", "~{0} min", "~{0} min", "~{0} min", "kb. {0} perc", "~{0} min"));
        c.put(Key.DURATION_HM, of("~{0} h {1} min", "ca. {0} Std. {1} Min.", "~{0} ч {1} мин", "~{0} h {1} min",
                "ca. {0} uur {1} min", "ok. {0} godz. {1} min", "~{0} год {1} хв", "~{0} h {1} min",
                "~{0} h {1} min", "~{0} h {1} min", "kb. {0} óra {1} perc", "~{0} h {1} min"));
        c.put(Key.TOUR_PRIVATE, of("Private tour", "Private Tour", "Индивидуальный тур", "Tour privato",
                "Privétour", "Wycieczka prywatna", "Індивідуальний тур", "Tour privado", "Soukromý výlet",
                "Tur privat", "Privát túra", "Visite privée"));
        c.put(Key.TOUR_SHARED, of("Shared tour", "Gruppentour", "Групповой тур", "Tour condiviso", "Groepstour",
                "Wycieczka grupowa", "Груповий тур", "Tour compartido", "Skupinový výlet", "Tur în grup",
                "Csoportos túra", "Visite en groupe"));
    }

    private static void pickup(Map<Key, Translated<String>> c) {
        c.put(Key.PICKUP_TITLE, of("Hotel pickup", "Hotelabholung", "Трансфер от отеля", "Pickup in hotel",
                "Ophalen bij hotel", "Odbiór z hotelu", "Трансфер від готелю", "Recogida en el hotel",
                "Vyzvednutí v hotelu", "Preluare de la hotel", "Felvétel a szállodából",
                "Prise en charge à l'hôtel"));
        c.put(Key.PICKUP_PENDING, of("Time to be confirmed", "Uhrzeit wird noch bestätigt",
                "Время будет подтверждено", "Orario da confermare", "Tijd wordt nog bevestigd",
                "Godzina do potwierdzenia", "Час буде підтверджено", "Hora por confirmar", "Čas bude potvrzen",
                "Ora urmează să fie confirmată", "Az időpont még egyeztetés alatt", "Horaire à confirmer"));
        c.put(Key.PICKUP_PENDING_BODY, of(
                "We confirm your exact pickup time and where to wait the day before your trip.",
                "Wir bestätigen Ihre genaue Abholzeit und den Wartepunkt am Tag vor Ihrem Ausflug.",
                "Мы подтвердим точное время трансфера и место ожидания за день до поездки.",
                "Confermiamo l'orario esatto e il punto d'attesa il giorno prima della tua escursione.",
                "We bevestigen je exacte ophaaltijd en wachtplek de dag voor je trip.",
                "Dokładną godzinę odbioru i miejsce oczekiwania potwierdzimy dzień przed wycieczką.",
                "Ми підтвердимо точний час трансферу та місце очікування за день до поїздки.",
                "Confirmamos la hora exacta de recogida y el punto de espera el día antes de tu excursión.",
                "Přesný čas vyzvednutí a místo čekání potvrdíme den před výletem.",
                "Confirmăm ora exactă de preluare și locul de așteptare cu o zi înainte de excursie.",
                "A pontos felvételi időpontot és a várakozási helyet a kirándulás előtti napon erősítjük meg.",
                "Nous confirmons l'heure exacte de prise en charge et le point d'attente la veille de votre "
                        + "excursion."));
        c.put(Key.PICKUP_ESTIMATE, of("Around {0}", "Gegen {0}", "Около {0}", "Verso le {0}", "Rond {0}",
                "Około {0}", "Близько {0}", "Sobre las {0}", "Kolem {0}", "În jurul orei {0}", "{0} körül",
                "Vers {0}"));
        c.put(Key.PICKUP_INCLUDED, of("Included in your total: {0}", "In Ihrem Gesamtpreis enthalten: {0}",
                "Включено в общую сумму: {0}", "Incluso nel totale: {0}", "Inbegrepen in je totaal: {0}",
                "Wliczone w sumę: {0}", "Включено до загальної суми: {0}", "Incluido en tu total: {0}",
                "Zahrnuto v celkové ceně: {0}", "Inclus în totalul dvs.: {0}", "Az összegben benne van: {0}",
                "Inclus dans votre total : {0}"));
        c.put(Key.PICKUP_CANCELLED_TITLE, of("Hotel pickup cancelled", "Hotelabholung storniert",
                "Трансфер от отеля отменён", "Pickup in hotel annullato", "Ophalen bij hotel geannuleerd",
                "Odbiór z hotelu anulowany", "Трансфер від готелю скасовано", "Recogida en el hotel cancelada",
                "Vyzvednutí v hotelu zrušeno", "Preluarea de la hotel a fost anulată", "A szállodai felvétel "
                        + "lemondva", "Prise en charge à l'hôtel annulée"));
        c.put(Key.PICKUP_CANCELLED_BODY, of(
                "Your trip is unaffected — please make your own way to the meeting point.",
                "Ihr Ausflug ist davon nicht betroffen — bitte kommen Sie selbst zum Treffpunkt.",
                "Это не влияет на вашу поездку — пожалуйста, добирайтесь до места встречи самостоятельно.",
                "La tua escursione non è interessata — raggiungi il punto d'incontro autonomamente.",
                "Je trip gaat gewoon door — kom zelf naar het ontmoetingspunt.",
                "Twoja wycieczka odbędzie się normalnie — prosimy dotrzeć do miejsca zbiórki we własnym zakresie.",
                "Це не впливає на вашу поїздку — будь ласка, дістаньтеся до місця зустрічі самостійно.",
                "Tu excursión no se ve afectada — acude por tu cuenta al punto de encuentro.",
                "Váš výlet to neovlivní — na místo setkání se prosím dopravte sami.",
                "Excursia nu este afectată — vă rugăm să ajungeți singur la punctul de întâlnire.",
                "A kirándulást ez nem érinti — kérjük, saját maga jusson el a találkozási pontra.",
                "Votre excursion n'est pas affectée — merci de vous rendre par vos propres moyens au point de "
                        + "rendez-vous."));
        c.put(Key.MEETING_TITLE, of("Meeting point", "Treffpunkt", "Место встречи", "Punto d'incontro",
                "Ontmoetingspunt", "Miejsce zbiórki", "Місце зустрічі", "Punto de encuentro", "Místo setkání",
                "Punct de întâlnire", "Találkozási pont", "Point de rendez-vous"));
        c.put(Key.MEETING_TBD, of("Meeting details will be shared before your trip.",
                "Die Details zum Treffpunkt erhalten Sie vor Ihrem Ausflug.",
                "Детали места встречи будут сообщены до поездки.",
                "I dettagli del punto d'incontro saranno comunicati prima dell'escursione.",
                "De details van het ontmoetingspunt volgen voor je trip.",
                "Szczegóły miejsca zbiórki przekażemy przed wycieczką.",
                "Деталі місця зустрічі повідомимо перед поїздкою.",
                "Los detalles del punto de encuentro se compartirán antes de tu excursión.",
                "Podrobnosti o místě setkání sdělíme před výletem.",
                "Detaliile punctului de întâlnire vor fi comunicate înainte de excursie.",
                "A találkozási pont részleteit a kirándulás előtt küldjük el.",
                "Les détails du point de rendez-vous seront communiqués avant votre excursion."));
    }

    private static void transfer(Map<Key, Translated<String>> c) {
        c.put(Key.LEG_PICKUP, of("Pickup ride", "Hinfahrt", "Трансфер туда", "Corsa di andata", "Heenrit",
                "Przejazd docelowy", "Трансфер туди", "Trayecto de ida", "Cesta tam", "Cursa de preluare",
                "Odaút", "Trajet aller"));
        c.put(Key.LEG_RETURN, of("Return ride", "Rückfahrt", "Обратный трансфер", "Corsa di ritorno", "Terugrit",
                "Przejazd powrotny", "Зворотний трансфер", "Trayecto de vuelta", "Cesta zpět", "Cursa de retur",
                "Visszaút", "Trajet retour"));
        c.put(Key.TRANSFER_ROUND, of("Round-trip transfer", "Transfer hin und zurück", "Трансфер туда и обратно",
                "Transfer andata e ritorno", "Retourtransfer", "Transfer w obie strony", "Трансфер туди й назад",
                "Traslado de ida y vuelta", "Transfer tam a zpět", "Transfer dus-întors", "Oda-vissza transzfer",
                "Transfert aller-retour"));
        c.put(Key.TRANSFER_ONE_WAY, of("One-way transfer", "Transfer einfach", "Трансфер в одну сторону",
                "Transfer di sola andata", "Enkele transfer", "Transfer w jedną stronę", "Трансфер в один бік",
                "Traslado de ida", "Jednosměrný transfer", "Transfer dus", "Egyirányú transzfer",
                "Transfert aller simple"));
        c.put(Key.ROUTE_FROM, of("From", "Von", "Откуда", "Da", "Van", "Skąd", "Звідки", "Desde", "Odkud",
                "De la", "Honnan", "De"));
        c.put(Key.ROUTE_TO, of("To", "Nach", "Куда", "A", "Naar", "Dokąd", "Куди", "Hasta", "Kam", "Către",
                "Hová", "À"));
        c.put(Key.VEHICLE_TITLE, of("Vehicle", "Fahrzeug", "Автомобиль", "Veicolo", "Voertuig", "Pojazd",
                "Автомобіль", "Vehículo", "Vozidlo", "Vehicul", "Jármű", "Véhicule"));
        c.put(Key.VEHICLE_UP_TO, of("up to {0} passengers", "bis zu {0} Personen", "до {0} пассажиров",
                "fino a {0} passeggeri", "tot {0} passagiers", "do {0} pasażerów", "до {0} пасажирів",
                "hasta {0} pasajeros", "až {0} cestujících", "până la {0} pasageri", "legfeljebb {0} utas",
                "jusqu'à {0} passagers"));
        c.put(Key.FEATURE_AC, of("A/C", "Klimaanlage", "Кондиционер", "Aria condizionata", "Airco",
                "Klimatyzacja", "Кондиціонер", "Aire acondicionado", "Klimatizace", "Aer condiționat",
                "Légkondicionálás", "Climatisation"));
        c.put(Key.FEATURE_WIFI, same("Wi-Fi"));
        c.put(Key.FEATURE_CHILD_SEAT, of("Child seat", "Kindersitz", "Детское кресло", "Seggiolino", "Kinderzitje",
                "Fotelik dziecięcy", "Дитяче крісло", "Silla infantil", "Dětská sedačka", "Scaun pentru copii",
                "Gyerekülés", "Siège enfant"));
        c.put(Key.FEATURE_ACCESSIBLE, of("Accessible", "Barrierefrei", "Доступно для инвалидных колясок",
                "Accessibile", "Toegankelijk", "Dostępny dla wózków", "Доступно для візків", "Accesible",
                "Bezbariérové", "Accesibil", "Akadálymentes", "Accessible"));
    }

    private static void flight(Map<Key, Translated<String>> c) {
        c.put(Key.FLIGHT_TITLE, of("Flight", "Flug", "Рейс", "Volo", "Vlucht", "Lot", "Рейс", "Vuelo", "Let",
                "Zbor", "Járat", "Vol"));
        c.put(Key.FLIGHT_NUMBER, of("Flight {0}", "Flug {0}", "Рейс {0}", "Volo {0}", "Vlucht {0}", "Lot {0}",
                "Рейс {0}", "Vuelo {0}", "Let {0}", "Zbor {0}", "{0} járat", "Vol {0}"));
        c.put(Key.FLIGHT_LANDS, of("lands {0}", "Landung {0}", "прибытие {0}", "atterra alle {0}", "landt {0}",
                "ląduje {0}", "прибуття {0}", "aterriza a las {0}", "přílet {0}", "aterizează la {0}",
                "érkezés {0}", "atterrit à {0}"));
        c.put(Key.FLIGHT_TAKES_OFF, of("takes off {0}", "Abflug {0}", "вылет {0}", "decolla alle {0}",
                "vertrekt {0}", "startuje {0}", "виліт {0}", "despega a las {0}", "odlet {0}",
                "decolează la {0}", "indulás {0}", "décolle à {0}"));
        c.put(Key.FLIGHT_FROM_AIRPORT, of("from {0}", "von {0}", "из {0}", "da {0}", "vanaf {0}", "z {0}",
                "з {0}", "desde {0}", "z {0}", "din {0}", "{0} felől", "depuis {0}"));
        c.put(Key.FLIGHT_TO_AIRPORT, of("to {0}", "nach {0}", "в {0}", "per {0}", "naar {0}", "do {0}", "до {0}",
                "a {0}", "do {0}", "spre {0}", "{0} felé", "vers {0}"));
    }

    private static void party(Map<Key, Translated<String>> c) {
        c.put(Key.PARTY_TITLE, of("Traveller details", "Angaben zu den Reisenden", "Данные путешественников",
                "Dati dei viaggiatori", "Reizigersgegevens", "Dane podróżnych", "Дані мандрівників",
                "Datos de los viajeros", "Údaje cestujících", "Detalii călători", "Utasadatok",
                "Informations voyageurs"));
        c.put(Key.PARTY_BOOKING_CONTACT, of("Booking contact", "Buchungskontakt", "Контакт для бронирования",
                "Contatto della prenotazione", "Boekingscontact", "Kontakt do rezerwacji", "Контакт бронювання",
                "Contacto de la reserva", "Kontakt rezervace", "Contact rezervare", "Foglalási kapcsolattartó",
                "Contact de réservation"));
        c.put(Key.PARTY_LEAD, of("Lead traveller", "Hauptreisender", "Основной путешественник",
                "Viaggiatore principale", "Hoofdreiziger", "Główny podróżny", "Основний мандрівник",
                "Viajero principal", "Hlavní cestující", "Călător principal", "Fő utas", "Voyageur principal"));
        c.put(Key.PARTY_ADULT, of("Adult {0}", "Erwachsener {0}", "Взрослый {0}", "Adulto {0}", "Volwassene {0}",
                "Dorosły {0}", "Дорослий {0}", "Adulto {0}", "Dospělý {0}", "Adult {0}", "{0}. felnőtt",
                "Adulte {0}"));
        c.put(Key.PARTY_CHILD, of("Child {0}", "Kind {0}", "Ребёнок {0}", "Bambino {0}", "Kind {0}",
                "Dziecko {0}", "Дитина {0}", "Niño {0}", "Dítě {0}", "Copil {0}", "{0}. gyermek", "Enfant {0}"));
        c.put(Key.PARTY_CHILD_AGE, of("{0} · age {1}", "{0} · {1} Jahre", "{0} · {1} лет", "{0} · {1} anni",
                "{0} · {1} jaar", "{0} · {1} lat", "{0} · {1} р.", "{0} · {1} años", "{0} · {1} let",
                "{0} · {1} ani", "{0} · {1} éves", "{0} · {1} ans"));
        c.put(Key.PARTY_ADULTS_ONE, of("{0} adult", "{0} Erwachsener", "{0} взрослый", "{0} adulto",
                "{0} volwassene", "{0} dorosły", "{0} дорослий", "{0} adulto", "{0} dospělý", "{0} adult",
                "{0} felnőtt", "{0} adulte"));
        c.put(Key.PARTY_ADULTS_OTHER, of("{0} adults", "{0} Erwachsene", "{0} взрослых", "{0} adulti",
                "{0} volwassenen", "{0} dorosłych", "{0} дорослих", "{0} adultos", "{0} dospělých", "{0} adulți",
                "{0} felnőtt", "{0} adultes"));
        c.put(Key.PARTY_CHILDREN_ONE, of("{0} child", "{0} Kind", "{0} ребёнок", "{0} bambino", "{0} kind",
                "{0} dziecko", "{0} дитина", "{0} niño", "{0} dítě", "{0} copil", "{0} gyermek", "{0} enfant"));
        c.put(Key.PARTY_CHILDREN_OTHER, of("{0} children", "{0} Kinder", "{0} детей", "{0} bambini",
                "{0} kinderen", "{0} dzieci", "{0} дітей", "{0} niños", "{0} dětí", "{0} copii", "{0} gyermek",
                "{0} enfants"));
    }

    private static void money(Map<Key, Translated<String>> c) {
        c.put(Key.MONEY_TITLE, of("Payment", "Zahlung", "Оплата", "Pagamento", "Betaling", "Płatność", "Оплата",
                "Pago", "Platba", "Plată", "Fizetés", "Paiement"));
        c.put(Key.MONEY_PAID, of("Paid", "Bezahlt", "Оплачено", "Pagato", "Betaald", "Zapłacono", "Сплачено",
                "Pagado", "Zaplaceno", "Plătit", "Fizetve", "Payé"));
        c.put(Key.MONEY_PAID_ON, of("Paid on", "Bezahlt am", "Дата оплаты", "Pagato il", "Betaald op",
                "Data płatności", "Дата оплати", "Pagado el", "Zaplaceno dne", "Plătit la", "Fizetés dátuma",
                "Payé le"));
    }

    private static void cancellation(Map<Key, Translated<String>> c) {
        c.put(Key.CANCEL_FREE_UNTIL, of("Free cancellation until {0}", "Kostenlose Stornierung bis {0}",
                "Бесплатная отмена до {0}", "Cancellazione gratuita fino al {0}", "Gratis annuleren tot {0}",
                "Bezpłatna anulacja do {0}", "Безкоштовне скасування до {0}",
                "Cancelación gratuita hasta el {0}", "Bezplatné zrušení do {0}", "Anulare gratuită până la {0}",
                "Ingyenes lemondás eddig: {0}", "Annulation gratuite jusqu'au {0}"));
        c.put(Key.CANCELLED_ON, of("Cancelled on {0}", "Storniert am {0}", "Отменено {0}", "Annullata il {0}",
                "Geannuleerd op {0}", "Anulowano {0}", "Скасовано {0}", "Cancelada el {0}", "Zrušeno {0}",
                "Anulată la {0}", "Lemondva: {0}", "Annulée le {0}"));
        c.put(Key.CANCELLED_REFUND, of("{0} was credited to your balance.",
                "{0} wurden Ihrem Guthaben gutgeschrieben.", "{0} зачислено на ваш баланс.",
                "{0} sono stati accreditati sul tuo saldo.", "{0} is bijgeschreven op je saldo.",
                "{0} zostało dopisane do Twojego salda.", "{0} зараховано на ваш баланс.",
                "Se han abonado {0} a tu saldo.", "{0} bylo připsáno na váš zůstatek.",
                "{0} au fost creditați în soldul dvs.", "{0} jóváírásra került az egyenlegén.",
                "{0} ont été crédités sur votre solde."));
        c.put(Key.CANCELLED_NO_REFUND, of("No refund was due under the terms of this booking.",
                "Nach den Bedingungen dieser Buchung bestand kein Anspruch auf Rückerstattung.",
                "По условиям этого бронирования возврат не предусмотрен.",
                "Secondo le condizioni di questa prenotazione non era previsto alcun rimborso.",
                "Volgens de voorwaarden van deze boeking was er geen restitutie verschuldigd.",
                "Zgodnie z warunkami tej rezerwacji zwrot nie przysługiwał.",
                "За умовами цього бронювання повернення не передбачено.",
                "Según las condiciones de esta reserva no correspondía reembolso.",
                "Podle podmínek této rezervace nevznikl nárok na vrácení peněz.",
                "Conform condițiilor acestei rezervări nu s-a cuvenit nicio rambursare.",
                "A foglalás feltételei szerint visszatérítés nem járt.",
                "Aucun remboursement n'était dû selon les conditions de cette réservation."));
    }

    private static void help(Map<Key, Translated<String>> c) {
        c.put(Key.HELP_TITLE, of("Need help?", "Brauchen Sie Hilfe?", "Нужна помощь?", "Serve aiuto?",
                "Hulp nodig?", "Potrzebujesz pomocy?", "Потрібна допомога?", "¿Necesitas ayuda?",
                "Potřebujete pomoc?", "Aveți nevoie de ajutor?", "Segítségre van szüksége?", "Besoin d'aide ?"));
        // The contact page promises "the emergency number is on your voucher". This is the line that keeps that
        // promise — and it is the reason the document is worth printing at all: somebody at a kerb at 06:00 needs
        // one number, not a website. Labelled 24/7 because the same line answers around the clock for guests
        // already travelling, even though ordinary support is 08:00–22:00.
        c.put(Key.HELP_EMERGENCY, of("Emergency, 24/7", "Notfall, rund um die Uhr", "Экстренная связь, 24/7",
                "Emergenze, 24/7", "Noodgevallen, 24/7", "Nagłe przypadki, 24/7", "Екстрений зв'язок, 24/7",
                "Emergencias, 24/7", "Naléhavé případy, 24/7", "Urgențe, 24/7", "Vészhelyzet, 0–24",
                "Urgences, 24h/24"));
        c.put(Key.HELP_IN_APP_CHAT, of("or message us in the app", "oder schreiben Sie uns in der App",
                "или напишите нам в приложении", "o scrivici nell'app", "of stuur ons een bericht in de app",
                "lub napisz do nas w aplikacji", "або напишіть нам у застосунку",
                "o escríbenos en la aplicación", "nebo nám napište v aplikaci", "sau scrie-ne în aplicație",
                "vagy írj nekünk az alkalmazásban", "ou écrivez-nous dans l'application"));
        c.put(Key.HELP_QUOTE_REFERENCE, of("Please quote your booking reference.",
                "Bitte geben Sie Ihre Buchungsnummer an.", "Пожалуйста, укажите номер бронирования.",
                "Indica il codice della prenotazione.", "Vermeld je boekingsnummer.",
                "Prosimy podać numer rezerwacji.", "Будь ласка, вкажіть номер бронювання.",
                "Indica tu referencia de reserva.", "Uveďte prosím číslo rezervace.",
                "Vă rugăm să menționați referința rezervării.", "Kérjük, adja meg a foglalási számát.",
                "Merci d'indiquer votre référence de réservation."));
    }

    private static void imprint(Map<Key, Translated<String>> c) {
        c.put(Key.IMPRINT_COURT, of("Commercial register", "Registergericht", "Торговый реестр",
                "Registro delle imprese", "Handelsregister", "Rejestr handlowy", "Торговий реєстр",
                "Registro mercantil", "Obchodní rejstřík", "Registrul comerțului", "Cégbíróság",
                "Registre du commerce"));
        c.put(Key.IMPRINT_REG_NUMBER, of("Registration number", "Registernummer", "Регистрационный номер",
                "Numero di registrazione", "Registratienummer", "Numer rejestrowy", "Реєстраційний номер",
                "Número de registro", "Registrační číslo", "Număr de înregistrare", "Cégjegyzékszám",
                "Numéro d'enregistrement"));
        c.put(Key.IMPRINT_DIRECTOR, of("Managing director", "Geschäftsführer", "Управляющий директор",
                "Amministratore delegato", "Directeur", "Dyrektor zarządzający", "Керуючий директор",
                "Director gerente", "Jednatel", "Director general", "Ügyvezető", "Gérant"));
        c.put(Key.IMPRINT_VAT, of("VAT ID", "USt-IdNr.", "НДС", "Partita IVA", "Btw-nummer", "NIP", "ПДВ",
                "NIF-IVA", "DIČ", "Cod TVA", "Adószám", "N° de TVA"));
    }
}
