package com.example.demo.email.domain.template.defaults;

import static com.example.demo.email.domain.template.EmailTranslations.of;

import com.example.demo.email.domain.template.TemplateCopy;

/**
 * The built-in copy for {@code SUPPLIER_REQUEST_WITHDRAWN} — the customer withdrew their booking request
 * before paying. One copy covers both moments it can land in: an unanswered request (no answer is needed
 * anymore) and an already-accepted one (release the capacity). Nothing was ever charged and nothing is owed.
 *
 * <p>A {@code SUPPLIER} template — renders in English at send time, all twelve translations filled.
 *
 * <p>Placeholders: {@code {companyName}}, {@code {reference}}, {@code {excursion}}, {@code {date}}.
 */
final class SupplierRequestWithdrawnDefault {

    private SupplierRequestWithdrawnDefault() {
    }

    static TemplateCopy copy() {
        return new TemplateCopy(
                of(
                        "Request withdrawn — no action needed for {reference}",
                        "Anfrage zurückgezogen — nichts zu tun für {reference}",
                        "Запрос отозван — действий по {reference} не требуется",
                        "Richiesta ritirata — nessuna azione necessaria per {reference}",
                        "Aanvraag ingetrokken — geen actie nodig voor {reference}",
                        "Zapytanie wycofane — brak działań dla {reference}",
                        "Запит відкликано — дій за {reference} не потрібно",
                        "Solicitud retirada — no se requiere acción para {reference}",
                        "Žádost stažena — u {reference} není třeba nic dělat",
                        "Cerere retrasă — nicio acțiune necesară pentru {reference}",
                        "A kérelmet visszavonták — nincs teendő: {reference}",
                        "Demande retirée — aucune action requise pour {reference}"),
                of(
                        """
                        Dear {companyName},

                        The customer has withdrawn booking request {reference} for {excursion} on {date}.

                        You do not need to answer it, and any capacity you were holding for it can be
                        released — no traveller will be taking this booking and nothing is owed on it.
                        """,
                        """
                        Sehr geehrtes Team von {companyName},

                        der Kunde hat die Buchungsanfrage {reference} für {excursion} am {date}
                        zurückgezogen.

                        Sie müssen sie nicht mehr beantworten, und dafür vorgehaltene Kapazitäten können
                        freigegeben werden — niemand wird diese Buchung antreten, und es ist nichts dafür
                        zu zahlen.
                        """,
                        """
                        Уважаемая команда {companyName},

                        клиент отозвал запрос на бронирование {reference} — {excursion}, {date}.

                        Отвечать на него больше не нужно, а удерживаемые под него места можно освободить —
                        никто не приедет по этому бронированию, и по нему ничего не причитается.
                        """,
                        """
                        Gentile team di {companyName},

                        il cliente ha ritirato la richiesta di prenotazione {reference} per {excursion}
                        del {date}.

                        Non serve più rispondere e la capacità eventualmente riservata può essere
                        liberata — nessun viaggiatore utilizzerà questa prenotazione e nulla è dovuto.
                        """,
                        """
                        Beste team van {companyName},

                        De klant heeft boekingsaanvraag {reference} voor {excursion} op {date}
                        ingetrokken.

                        U hoeft er niet meer op te antwoorden, en eventueel vastgehouden capaciteit kan
                        worden vrijgegeven — niemand neemt deze boeking af en er is niets verschuldigd.
                        """,
                        """
                        Szanowny zespole {companyName},

                        klient wycofał zapytanie o rezerwację {reference} na {excursion}, {date}.

                        Nie trzeba już na nie odpowiadać, a ewentualnie zarezerwowane miejsca można
                        zwolnić — nikt nie skorzysta z tej rezerwacji i nic z jej tytułu się nie należy.
                        """,
                        """
                        Шановна командо {companyName},

                        клієнт відкликав запит на бронювання {reference} — {excursion}, {date}.

                        Відповідати на нього більше не потрібно, а утримувані під нього місця можна
                        звільнити — ніхто не скористається цим бронюванням, і за ним нічого не належить.
                        """,
                        """
                        Estimado equipo de {companyName}:

                        El cliente ha retirado la solicitud de reserva {reference} para {excursion} el
                        {date}.

                        Ya no es necesario responderla, y la capacidad que tuvieran reservada puede
                        liberarse — ningún viajero utilizará esta reserva y no se debe nada por ella.
                        """,
                        """
                        Vážený týme {companyName},

                        zákazník stáhl žádost o rezervaci {reference} na {excursion}, {date}.

                        Už na ni nemusíte odpovídat a případně blokovanou kapacitu můžete uvolnit — nikdo
                        tuto rezervaci nevyužije a nic se za ni nedluží.
                        """,
                        """
                        Stimată echipă {companyName},

                        Clientul a retras cererea de rezervare {reference} pentru {excursion} din {date}.

                        Nu mai este nevoie să răspundeți, iar capacitatea reținută poate fi eliberată —
                        niciun călător nu va folosi această rezervare și nu se datorează nimic pentru ea.
                        """,
                        """
                        Tisztelt {companyName} csapat!

                        Az ügyfél visszavonta a(z) {reference} foglalási kérelmet a(z) {excursion}
                        programra ({date}).

                        Már nem kell válaszolniuk rá, és az esetlegesen fenntartott kapacitást
                        felszabadíthatják — ezt a foglalást senki nem veszi igénybe, és nem jár érte
                        semmi.
                        """,
                        """
                        Chère équipe de {companyName},

                        Le client a retiré la demande de réservation {reference} pour {excursion} le
                        {date}.

                        Vous n'avez plus besoin d'y répondre, et la capacité éventuellement retenue peut
                        être libérée — aucun voyageur ne prendra cette réservation et rien n'est dû à ce
                        titre.
                        """));
    }
}
