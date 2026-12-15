package com.example.demo.email.domain.template.defaults;

import static com.example.demo.email.domain.template.EmailTranslations.of;

import com.example.demo.email.domain.template.TemplateCopy;

/**
 * The built-in copy for {@code BOOKING_REQUEST_CONFIRMED} — the operator said yes: the customer's spot is
 * held and they must complete the payment via {@code {payLink}} before {@code {payUntil}}, or the
 * confirmation lapses.
 *
 * <p>The deadline is the load-bearing sentence: a confirmed request that is never paid expires, so the
 * mail states plainly that the spot is only held until then.
 *
 * <p>Placeholders: {@code {displayName}}, {@code {reference}}, {@code {excursion}}, {@code {date}},
 * {@code {payLink}}, {@code {payUntil}}.
 */
final class BookingRequestConfirmedDefault {

    private BookingRequestConfirmedDefault() {
    }

    static TemplateCopy copy() {
        return new TemplateCopy(
                of(
                        "Confirmed — complete your payment for {reference}",
                        "Bestätigt — schließen Sie die Zahlung für {reference} ab",
                        "Подтверждено — завершите оплату по {reference}",
                        "Confermato — completa il pagamento per {reference}",
                        "Bevestigd — rond je betaling voor {reference} af",
                        "Potwierdzono — dokończ płatność za {reference}",
                        "Підтверджено — завершіть оплату за {reference}",
                        "Confirmado — complete el pago de {reference}",
                        "Potvrzeno — dokončete platbu za {reference}",
                        "Confirmat — finalizați plata pentru {reference}",
                        "Megerősítve — fejezze be a fizetést: {reference}",
                        "Confirmé — finalisez votre paiement pour {reference}"),
                of(
                        """
                        Dear {displayName},

                        Good news — the operator has confirmed your request {reference} for {excursion}
                        on {date}. Your spot is now held for you.

                        Please complete your payment here: {payLink}

                        The confirmation is held until {payUntil} — after that it lapses and the spot is
                        released.
                        """,
                        """
                        Liebe:r {displayName},

                        gute Nachrichten — der Veranstalter hat Ihre Anfrage {reference} für {excursion}
                        am {date} bestätigt. Ihr Platz ist jetzt für Sie reserviert.

                        Bitte schließen Sie Ihre Zahlung hier ab: {payLink}

                        Die Bestätigung gilt bis {payUntil} — danach verfällt sie und der Platz wird
                        wieder freigegeben.
                        """,
                        """
                        Уважаемый(ая) {displayName},

                        хорошие новости — организатор подтвердил ваш запрос {reference} на {excursion},
                        {date}. Место закреплено за вами.

                        Пожалуйста, завершите оплату здесь: {payLink}

                        Подтверждение действует до {payUntil} — после этого оно истекает, и место
                        освобождается.
                        """,
                        """
                        Gentile {displayName},

                        buone notizie — l'operatore ha confermato la tua richiesta {reference} per
                        {excursion} del {date}. Il tuo posto è ora riservato.

                        Completa il pagamento qui: {payLink}

                        La conferma resta valida fino al {payUntil} — dopodiché decade e il posto viene
                        liberato.
                        """,
                        """
                        Beste {displayName},

                        Goed nieuws — de organisator heeft je aanvraag {reference} voor {excursion} op
                        {date} bevestigd. Je plek wordt nu voor je vastgehouden.

                        Rond je betaling hier af: {payLink}

                        De bevestiging blijft geldig tot {payUntil} — daarna vervalt ze en komt de plek
                        weer vrij.
                        """,
                        """
                        Szanowna(y) {displayName},

                        dobra wiadomość — organizator potwierdził Twoje zapytanie {reference} na
                        {excursion}, {date}. Twoje miejsce jest już zarezerwowane.

                        Dokończ płatność tutaj: {payLink}

                        Potwierdzenie obowiązuje do {payUntil} — po tym terminie wygasa, a miejsce zostaje
                        zwolnione.
                        """,
                        """
                        Шановний(а) {displayName},

                        гарні новини — організатор підтвердив ваш запит {reference} на {excursion},
                        {date}. Місце закріплено за вами.

                        Будь ласка, завершіть оплату тут: {payLink}

                        Підтвердження діє до {payUntil} — після цього воно втрачає чинність, і місце
                        звільняється.
                        """,
                        """
                        Estimado/a {displayName}:

                        Buenas noticias — el operador ha confirmado su solicitud {reference} para
                        {excursion} el {date}. Su plaza queda reservada.

                        Complete su pago aquí: {payLink}

                        La confirmación se mantiene hasta el {payUntil} — después caduca y la plaza se
                        libera.
                        """,
                        """
                        Vážená(ý) {displayName},

                        dobrá zpráva — pořadatel potvrdil vaši žádost {reference} na {excursion},
                        {date}. Vaše místo je nyní rezervováno.

                        Dokončete prosím platbu zde: {payLink}

                        Potvrzení platí do {payUntil} — poté propadá a místo se uvolní.
                        """,
                        """
                        Stimate/Stimată {displayName},

                        Vești bune — operatorul a confirmat cererea dumneavoastră {reference} pentru
                        {excursion} din {date}. Locul vă este acum rezervat.

                        Vă rugăm să finalizați plata aici: {payLink}

                        Confirmarea este valabilă până la {payUntil} — după aceea expiră, iar locul se
                        eliberează.
                        """,
                        """
                        Kedves {displayName}!

                        Jó hír — a szervező megerősítette a(z) {reference} kérelmét a(z) {excursion}
                        programra ({date}). A helyét mostantól fenntartjuk.

                        Kérjük, fejezze be a fizetést itt: {payLink}

                        A megerősítés {payUntil}-ig érvényes — utána lejár, és a hely felszabadul.
                        """,
                        """
                        Chère/Cher {displayName},

                        Bonne nouvelle — l'opérateur a confirmé votre demande {reference} pour {excursion}
                        le {date}. Votre place est maintenant réservée.

                        Veuillez finaliser votre paiement ici : {payLink}

                        La confirmation est maintenue jusqu'au {payUntil} — passé ce délai, elle expire et
                        la place est libérée.
                        """));
    }
}
