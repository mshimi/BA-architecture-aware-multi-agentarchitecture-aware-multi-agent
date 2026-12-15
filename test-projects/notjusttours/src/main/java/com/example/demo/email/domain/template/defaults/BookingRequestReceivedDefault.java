package com.example.demo.email.domain.template.defaults;

import static com.example.demo.email.domain.template.EmailTranslations.of;

import com.example.demo.email.domain.template.TemplateCopy;

/**
 * The built-in copy for {@code BOOKING_REQUEST_RECEIVED} — the customer submitted an on-request order and
 * nothing has been charged: we are asking the operator, and they will hear back by {@code {answerUntil}}.
 *
 * <p>The one thing this mail must make unmistakable is that <strong>no money has moved</strong> — an
 * on-request order looks like a purchase on screen, and a customer who thinks they paid will dispute a
 * charge that never happened.
 *
 * <p>Placeholders: {@code {displayName}}, {@code {reference}}, {@code {excursion}}, {@code {date}},
 * {@code {answerUntil}}.
 */
final class BookingRequestReceivedDefault {

    private BookingRequestReceivedDefault() {
    }

    static TemplateCopy copy() {
        return new TemplateCopy(
                of(
                        "We are checking availability — request {reference}",
                        "Wir prüfen die Verfügbarkeit — Anfrage {reference}",
                        "Проверяем наличие мест — запрос {reference}",
                        "Stiamo verificando la disponibilità — richiesta {reference}",
                        "We controleren de beschikbaarheid — aanvraag {reference}",
                        "Sprawdzamy dostępność — zapytanie {reference}",
                        "Перевіряємо наявність місць — запит {reference}",
                        "Estamos comprobando la disponibilidad — solicitud {reference}",
                        "Ověřujeme dostupnost — žádost {reference}",
                        "Verificăm disponibilitatea — cererea {reference}",
                        "Ellenőrizzük az elérhetőséget — kérelem {reference}",
                        "Nous vérifions la disponibilité — demande {reference}"),
                of(
                        """
                        Dear {displayName},

                        Thank you for your booking request {reference} for {excursion} on {date}. This
                        experience is confirmed by the local operator, so we have asked them to confirm
                        your spot.

                        Nothing has been charged — you only pay once the operator confirms. You will hear
                        from us by {answerUntil} at the latest.
                        """,
                        """
                        Liebe:r {displayName},

                        vielen Dank für Ihre Buchungsanfrage {reference} für {excursion} am {date}. Dieses
                        Erlebnis wird vom örtlichen Veranstalter bestätigt, daher haben wir ihn gebeten,
                        Ihren Platz zu bestätigen.

                        Es wurde nichts abgebucht — Sie zahlen erst, wenn der Veranstalter bestätigt hat.
                        Spätestens bis {answerUntil} hören Sie von uns.
                        """,
                        """
                        Уважаемый(ая) {displayName},

                        спасибо за ваш запрос на бронирование {reference} — {excursion}, {date}. Эту
                        экскурсию подтверждает местный организатор, и мы попросили его подтвердить ваше
                        место.

                        Деньги не списаны — вы платите только после подтверждения организатора. Мы ответим
                        вам не позднее {answerUntil}.
                        """,
                        """
                        Gentile {displayName},

                        grazie per la richiesta di prenotazione {reference} per {excursion} del {date}.
                        Questa esperienza viene confermata dall'operatore locale, al quale abbiamo chiesto
                        di confermare il tuo posto.

                        Non è stato addebitato nulla — pagherai solo dopo la conferma dell'operatore.
                        Riceverai una risposta entro {answerUntil}.
                        """,
                        """
                        Beste {displayName},

                        Bedankt voor je boekingsaanvraag {reference} voor {excursion} op {date}. Deze
                        ervaring wordt bevestigd door de lokale organisator, dus we hebben hem gevraagd je
                        plek te bevestigen.

                        Er is niets afgeschreven — je betaalt pas zodra de organisator bevestigt. Je hoort
                        uiterlijk {answerUntil} van ons.
                        """,
                        """
                        Szanowna(y) {displayName},

                        dziękujemy za zapytanie o rezerwację {reference} — {excursion}, {date}. To
                        doświadczenie potwierdza lokalny organizator, więc poprosiliśmy go o potwierdzenie
                        Twojego miejsca.

                        Nic nie zostało pobrane — płacisz dopiero po potwierdzeniu przez organizatora.
                        Odpowiemy najpóźniej do {answerUntil}.
                        """,
                        """
                        Шановний(а) {displayName},

                        дякуємо за ваш запит на бронювання {reference} — {excursion}, {date}. Цю екскурсію
                        підтверджує місцевий організатор, і ми попросили його підтвердити ваше місце.

                        Кошти не списано — ви платите лише після підтвердження організатора. Ми відповімо
                        вам не пізніше {answerUntil}.
                        """,
                        """
                        Estimado/a {displayName}:

                        Gracias por su solicitud de reserva {reference} para {excursion} el {date}. Esta
                        experiencia la confirma el operador local, así que le hemos pedido que confirme su
                        plaza.

                        No se ha cobrado nada — solo pagará cuando el operador confirme. Tendrá noticias
                        nuestras a más tardar el {answerUntil}.
                        """,
                        """
                        Vážená(ý) {displayName},

                        děkujeme za vaši žádost o rezervaci {reference} — {excursion}, {date}. Tento
                        zážitek potvrzuje místní pořadatel, kterého jsme požádali o potvrzení vašeho místa.

                        Nic nebylo strženo — platíte až po potvrzení pořadatelem. Ozveme se vám nejpozději
                        do {answerUntil}.
                        """,
                        """
                        Stimate/Stimată {displayName},

                        Vă mulțumim pentru cererea de rezervare {reference} pentru {excursion} din {date}.
                        Această experiență este confirmată de operatorul local, căruia i-am cerut să vă
                        confirme locul.

                        Nu s-a încasat nimic — plătiți doar după confirmarea operatorului. Veți primi
                        răspuns cel târziu până la {answerUntil}.
                        """,
                        """
                        Kedves {displayName}!

                        Köszönjük a(z) {reference} foglalási kérelmét a(z) {excursion} programra ({date}).
                        Ezt az élményt a helyi szervező erősíti meg, ezért megkértük, hogy erősítse meg a
                        helyét.

                        Semmit nem vontunk le — csak a szervező megerősítése után fizet. Legkésőbb
                        {answerUntil}-ig jelentkezünk.
                        """,
                        """
                        Chère/Cher {displayName},

                        Merci pour votre demande de réservation {reference} pour {excursion} le {date}.
                        Cette expérience est confirmée par l'opérateur local, à qui nous avons demandé de
                        confirmer votre place.

                        Rien n'a été débité — vous ne payez qu'une fois la confirmation de l'opérateur
                        reçue. Vous aurez de nos nouvelles au plus tard le {answerUntil}.
                        """));
    }
}
