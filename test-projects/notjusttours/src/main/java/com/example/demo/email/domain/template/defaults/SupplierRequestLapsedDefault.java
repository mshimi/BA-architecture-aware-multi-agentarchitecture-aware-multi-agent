package com.example.demo.email.domain.template.defaults;

import static com.example.demo.email.domain.template.EmailTranslations.of;

import com.example.demo.email.domain.template.TemplateCopy;

/**
 * The built-in copy for {@code SUPPLIER_REQUEST_LAPSED} — the company accepted a booking request but the
 * customer never paid, so the confirmation lapsed: stand the capacity down. Only sent when the supplier had
 * said yes; an unanswered request expires without a word, because there is nothing to stand down from.
 *
 * <p>A {@code SUPPLIER} template — renders in English at send time, all twelve translations filled.
 *
 * <p>Placeholders: {@code {companyName}}, {@code {reference}}, {@code {excursion}}, {@code {date}}.
 */
final class SupplierRequestLapsedDefault {

    private SupplierRequestLapsedDefault() {
    }

    static TemplateCopy copy() {
        return new TemplateCopy(
                of(
                        "Request lapsed — release the spot for {reference}",
                        "Anfrage verfallen — Platz für {reference} freigeben",
                        "Запрос истёк — освободите место по {reference}",
                        "Richiesta scaduta — liberare il posto per {reference}",
                        "Aanvraag vervallen — geef de plek voor {reference} vrij",
                        "Zapytanie wygasło — zwolnij miejsce dla {reference}",
                        "Запит сплив — звільніть місце за {reference}",
                        "Solicitud caducada — libere la plaza de {reference}",
                        "Žádost propadla — uvolněte místo pro {reference}",
                        "Cererea a expirat — eliberați locul pentru {reference}",
                        "A kérelem lejárt — szabadítsa fel a helyet: {reference}",
                        "Demande expirée — libérez la place pour {reference}"),
                of(
                        """
                        Dear {companyName},

                        You had accepted booking request {reference} for {excursion} on {date}, but the
                        customer did not complete the payment in time, so the confirmation has lapsed.

                        Please release any capacity you were holding for it — no traveller will be taking
                        this booking and nothing is owed on it.
                        """,
                        """
                        Sehr geehrtes Team von {companyName},

                        Sie hatten die Buchungsanfrage {reference} für {excursion} am {date} angenommen,
                        doch der Kunde hat die Zahlung nicht rechtzeitig abgeschlossen — die Bestätigung
                        ist damit verfallen.

                        Bitte geben Sie dafür vorgehaltene Kapazitäten wieder frei — niemand wird diese
                        Buchung antreten, und es ist nichts dafür zu zahlen.
                        """,
                        """
                        Уважаемая команда {companyName},

                        вы приняли запрос на бронирование {reference} — {excursion}, {date}, но клиент не
                        завершил оплату вовремя, поэтому подтверждение истекло.

                        Пожалуйста, освободите удерживаемые под него места — никто не приедет по этому
                        бронированию, и по нему ничего не причитается.
                        """,
                        """
                        Gentile team di {companyName},

                        avevate accettato la richiesta di prenotazione {reference} per {excursion} del
                        {date}, ma il cliente non ha completato il pagamento in tempo: la conferma è
                        quindi decaduta.

                        Vi preghiamo di liberare la capacità eventualmente riservata — nessun viaggiatore
                        utilizzerà questa prenotazione e nulla è dovuto.
                        """,
                        """
                        Beste team van {companyName},

                        U had boekingsaanvraag {reference} voor {excursion} op {date} geaccepteerd, maar
                        de klant heeft de betaling niet op tijd afgerond — de bevestiging is daarmee
                        vervallen.

                        Geef eventueel vastgehouden capaciteit weer vrij — niemand neemt deze boeking af
                        en er is niets verschuldigd.
                        """,
                        """
                        Szanowny zespole {companyName},

                        przyjęliście zapytanie o rezerwację {reference} na {excursion}, {date}, ale klient
                        nie dokończył płatności na czas — potwierdzenie wygasło.

                        Prosimy o zwolnienie ewentualnie zarezerwowanych miejsc — nikt nie skorzysta z tej
                        rezerwacji i nic z jej tytułu się nie należy.
                        """,
                        """
                        Шановна командо {companyName},

                        ви прийняли запит на бронювання {reference} — {excursion}, {date}, але клієнт не
                        завершив оплату вчасно, тож підтвердження втратило чинність.

                        Будь ласка, звільніть утримувані під нього місця — ніхто не скористається цим
                        бронюванням, і за ним нічого не належить.
                        """,
                        """
                        Estimado equipo de {companyName}:

                        Habían aceptado la solicitud de reserva {reference} para {excursion} el {date},
                        pero el cliente no completó el pago a tiempo, por lo que la confirmación ha
                        caducado.

                        Liberen la capacidad que tuvieran reservada — ningún viajero utilizará esta
                        reserva y no se debe nada por ella.
                        """,
                        """
                        Vážený týme {companyName},

                        přijali jste žádost o rezervaci {reference} na {excursion}, {date}, ale zákazník
                        včas nedokončil platbu — potvrzení tedy propadlo.

                        Uvolněte prosím případně blokovanou kapacitu — nikdo tuto rezervaci nevyužije a
                        nic se za ni nedluží.
                        """,
                        """
                        Stimată echipă {companyName},

                        Ați acceptat cererea de rezervare {reference} pentru {excursion} din {date}, dar
                        clientul nu a finalizat plata la timp, așa că confirmarea a expirat.

                        Vă rugăm să eliberați capacitatea reținută — niciun călător nu va folosi această
                        rezervare și nu se datorează nimic pentru ea.
                        """,
                        """
                        Tisztelt {companyName} csapat!

                        Elfogadták a(z) {reference} foglalási kérelmet a(z) {excursion} programra
                        ({date}), de az ügyfél nem fejezte be időben a fizetést — a megerősítés így
                        lejárt.

                        Kérjük, szabadítsák fel az esetlegesen fenntartott kapacitást — ezt a foglalást
                        senki nem veszi igénybe, és nem jár érte semmi.
                        """,
                        """
                        Chère équipe de {companyName},

                        Vous aviez accepté la demande de réservation {reference} pour {excursion} le
                        {date}, mais le client n'a pas finalisé le paiement à temps : la confirmation a
                        donc expiré.

                        Merci de libérer la capacité éventuellement retenue — aucun voyageur ne prendra
                        cette réservation et rien n'est dû à ce titre.
                        """));
    }
}
