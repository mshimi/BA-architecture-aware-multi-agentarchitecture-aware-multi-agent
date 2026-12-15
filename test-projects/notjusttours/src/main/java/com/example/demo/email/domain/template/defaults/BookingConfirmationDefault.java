package com.example.demo.email.domain.template.defaults;

import static com.example.demo.email.domain.template.EmailTranslations.of;

import com.example.demo.email.domain.template.TemplateCopy;

/**
 * The built-in copy for {@code BOOKING_CONFIRMATION} — the mail that lands the moment a paid order line
 * becomes a booking, carrying the {@code BKG-} reference the customer tracks everything under.
 *
 * <p>One mail per BOOKING, not per order: the reference in the subject is what support asks for and what the
 * bookings page lists, and an order with several bookings sends several confirmations that each stand on
 * their own. {@code {orderReference}} ties them back to the one payment; {@code {total}} arrives already
 * formatted (amount + currency), so the template never touches a number.
 *
 * <p>Placeholders: {@code {displayName}}, {@code {reference}}, {@code {orderReference}}, {@code {total}}.
 */
final class BookingConfirmationDefault {

    private BookingConfirmationDefault() {
    }

    static TemplateCopy copy() {
        return new TemplateCopy(
                of(
                        "Your booking {reference} is confirmed",
                        "Deine Buchung {reference} ist bestätigt",
                        "Ваша бронь {reference} подтверждена",
                        "La tua prenotazione {reference} è confermata",
                        "Je boeking {reference} is bevestigd",
                        "Twoja rezerwacja {reference} jest potwierdzona",
                        "Ваше бронювання {reference} підтверджено",
                        "Tu reserva {reference} está confirmada",
                        "Vaše rezervace {reference} je potvrzena",
                        "Rezervarea ta {reference} este confirmată",
                        "A(z) {reference} foglalásod megerősítve",
                        "Votre réservation {reference} est confirmée"),
                of(
                        """
                        Hello {displayName},

                        Thank you — your payment went through and your booking is confirmed.

                        Booking reference: {reference}
                        Order: {orderReference}
                        Paid: {total}

                        You can see every detail, your entry pass and any pickup information under My bookings
                        on our website. We will email you again as soon as there is news about your trip.
                        """,
                        """
                        Hallo {displayName},

                        vielen Dank — deine Zahlung ist eingegangen und deine Buchung ist bestätigt.

                        Buchungsreferenz: {reference}
                        Bestellung: {orderReference}
                        Bezahlt: {total}

                        Alle Details, deinen Eintrittspass und alle Abholinformationen findest du unter
                        "Meine Buchungen" auf unserer Website. Sobald es Neuigkeiten zu deiner Reise gibt,
                        melden wir uns per E-Mail.
                        """,
                        """
                        Здравствуйте, {displayName}!

                        Спасибо — ваш платёж прошёл, бронь подтверждена.

                        Номер брони: {reference}
                        Заказ: {orderReference}
                        Оплачено: {total}

                        Все детали, входной билет и информацию о трансфере вы найдёте в разделе «Мои
                        бронирования» на нашем сайте. Как только появятся новости о вашей поездке, мы напишем ещё раз.
                        """,
                        """
                        Ciao {displayName},

                        grazie — il pagamento è andato a buon fine e la tua prenotazione è confermata.

                        Riferimento prenotazione: {reference}
                        Ordine: {orderReference}
                        Pagato: {total}

                        Trovi tutti i dettagli, il pass d'ingresso e le informazioni sul transfer nella sezione
                        "Le mie prenotazioni" sul nostro sito. Ti scriveremo appena ci saranno novità sul tuo viaggio.
                        """,
                        """
                        Hallo {displayName},

                        bedankt — je betaling is gelukt en je boeking is bevestigd.

                        Boekingsreferentie: {reference}
                        Bestelling: {orderReference}
                        Betaald: {total}

                        Alle details, je toegangspas en eventuele ophaalinformatie vind je onder
                        "Mijn boekingen" op onze website. Zodra er nieuws is over je reis, mailen we je opnieuw.
                        """,
                        """
                        Cześć {displayName},

                        dziękujemy — płatność dotarła i rezerwacja jest potwierdzona.

                        Numer rezerwacji: {reference}
                        Zamówienie: {orderReference}
                        Zapłacono: {total}

                        Wszystkie szczegóły, wejściówkę i informacje o odbiorze znajdziesz w sekcji
                        „Moje rezerwacje" na naszej stronie. Napiszemy ponownie, gdy tylko pojawią się nowości
                        dotyczące Twojej wycieczki.
                        """,
                        """
                        Вітаємо, {displayName}!

                        Дякуємо — ваш платіж пройшов, бронювання підтверджено.

                        Номер бронювання: {reference}
                        Замовлення: {orderReference}
                        Сплачено: {total}

                        Усі деталі, вхідний квиток та інформацію про трансфер ви знайдете в розділі «Мої
                        бронювання» на нашому сайті. Щойно з'являться новини про вашу поїздку, ми напишемо ще раз.
                        """,
                        """
                        Hola {displayName}:

                        Gracias — tu pago se ha completado y tu reserva está confirmada.

                        Referencia de la reserva: {reference}
                        Pedido: {orderReference}
                        Pagado: {total}

                        Encontrarás todos los detalles, tu pase de entrada y la información de recogida en
                        "Mis reservas" en nuestra web. Te escribiremos de nuevo en cuanto haya novedades sobre tu viaje.
                        """,
                        """
                        Dobrý den, {displayName},

                        děkujeme — platba proběhla a vaše rezervace je potvrzena.

                        Číslo rezervace: {reference}
                        Objednávka: {orderReference}
                        Zaplaceno: {total}

                        Všechny podrobnosti, vstupenku i informace o vyzvednutí najdete v sekci
                        „Moje rezervace" na našem webu. Jakmile budou novinky k vašemu výletu, napíšeme vám znovu.
                        """,
                        """
                        Bună, {displayName},

                        mulțumim — plata a fost efectuată și rezervarea ta este confirmată.

                        Referința rezervării: {reference}
                        Comandă: {orderReference}
                        Plătit: {total}

                        Găsești toate detaliile, biletul de intrare și informațiile despre preluare la
                        „Rezervările mele" pe site-ul nostru. Îți scriem din nou imediat ce apar noutăți despre excursia ta.
                        """,
                        """
                        Szia {displayName},

                        köszönjük — a fizetés megérkezett, a foglalásod megerősítve.

                        Foglalási hivatkozás: {reference}
                        Rendelés: {orderReference}
                        Fizetve: {total}

                        Minden részletet, a belépőt és a felvételi információkat a „Foglalásaim" alatt találod
                        az oldalunkon. Amint hír van az utazásodról, újra írunk.
                        """,
                        """
                        Bonjour {displayName},

                        merci — votre paiement a bien été reçu et votre réservation est confirmée.

                        Référence de la réservation : {reference}
                        Commande : {orderReference}
                        Payé : {total}

                        Vous trouverez tous les détails, votre pass d'entrée et les informations de prise en
                        charge dans « Mes réservations » sur notre site. Nous vous écrirons dès qu'il y aura du
                        nouveau concernant votre excursion.
                        """));
    }
}
