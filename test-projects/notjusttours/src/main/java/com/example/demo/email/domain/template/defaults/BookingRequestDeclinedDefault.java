package com.example.demo.email.domain.template.defaults;

import static com.example.demo.email.domain.template.EmailTranslations.of;

import com.example.demo.email.domain.template.TemplateCopy;

/**
 * The built-in copy for {@code BOOKING_REQUEST_DECLINED} — the operator could not take the booking. The
 * apology, with the one fact that defuses it: nothing was ever charged. {@code {note}} carries the
 * operator's reason when one was recorded, pre-composed (possibly empty) so the copy never renders an
 * empty "Reason:" line.
 *
 * <p>Placeholders: {@code {displayName}}, {@code {reference}}, {@code {excursion}}, {@code {date}},
 * {@code {note}}.
 */
final class BookingRequestDeclinedDefault {

    private BookingRequestDeclinedDefault() {
    }

    static TemplateCopy copy() {
        return new TemplateCopy(
                of(
                        "Unfortunately not available — request {reference}",
                        "Leider nicht verfügbar — Anfrage {reference}",
                        "К сожалению, недоступно — запрос {reference}",
                        "Purtroppo non disponibile — richiesta {reference}",
                        "Helaas niet beschikbaar — aanvraag {reference}",
                        "Niestety niedostępne — zapytanie {reference}",
                        "На жаль, недоступно — запит {reference}",
                        "Lamentablemente no disponible — solicitud {reference}",
                        "Bohužel není k dispozici — žádost {reference}",
                        "Din păcate indisponibil — cererea {reference}",
                        "Sajnos nem elérhető — kérelem {reference}",
                        "Malheureusement indisponible — demande {reference}"),
                of(
                        """
                        Dear {displayName},

                        We are sorry — the operator could not confirm your request {reference} for
                        {excursion} on {date}. {note}

                        Nothing has been charged. Your other bookings, if any, are not affected — and we
                        would love to help you find an alternative for that day.
                        """,
                        """
                        Liebe:r {displayName},

                        es tut uns leid — der Veranstalter konnte Ihre Anfrage {reference} für {excursion}
                        am {date} nicht bestätigen. {note}

                        Es wurde nichts abgebucht. Ihre übrigen Buchungen sind davon nicht betroffen — und
                        wir helfen Ihnen gern, eine Alternative für diesen Tag zu finden.
                        """,
                        """
                        Уважаемый(ая) {displayName},

                        нам очень жаль — организатор не смог подтвердить ваш запрос {reference} на
                        {excursion}, {date}. {note}

                        Деньги не списывались. Другие ваши бронирования это не затрагивает — и мы с
                        радостью поможем подобрать альтернативу на этот день.
                        """,
                        """
                        Gentile {displayName},

                        ci dispiace — l'operatore non ha potuto confermare la tua richiesta {reference}
                        per {excursion} del {date}. {note}

                        Non è stato addebitato nulla. Le tue altre prenotazioni non sono interessate — e
                        saremo felici di aiutarti a trovare un'alternativa per quel giorno.
                        """,
                        """
                        Beste {displayName},

                        Het spijt ons — de organisator kon je aanvraag {reference} voor {excursion} op
                        {date} niet bevestigen. {note}

                        Er is niets afgeschreven. Je andere boekingen blijven gewoon staan — en we helpen
                        je graag een alternatief voor die dag te vinden.
                        """,
                        """
                        Szanowna(y) {displayName},

                        przykro nam — organizator nie mógł potwierdzić Twojego zapytania {reference} na
                        {excursion}, {date}. {note}

                        Nic nie zostało pobrane. Twoje pozostałe rezerwacje pozostają bez zmian — chętnie
                        pomożemy znaleźć alternatywę na ten dzień.
                        """,
                        """
                        Шановний(а) {displayName},

                        нам шкода — організатор не зміг підтвердити ваш запит {reference} на {excursion},
                        {date}. {note}

                        Кошти не списувалися. Інших ваших бронювань це не стосується — і ми радо
                        допоможемо підібрати альтернативу на цей день.
                        """,
                        """
                        Estimado/a {displayName}:

                        Lo sentimos — el operador no pudo confirmar su solicitud {reference} para
                        {excursion} el {date}. {note}

                        No se ha cobrado nada. Sus demás reservas no se ven afectadas — y estaremos
                        encantados de ayudarle a encontrar una alternativa para ese día.
                        """,
                        """
                        Vážená(ý) {displayName},

                        je nám líto — pořadatel nemohl potvrdit vaši žádost {reference} na {excursion},
                        {date}. {note}

                        Nic nebylo strženo. Vašich ostatních rezervací se to netýká — a rádi vám pomůžeme
                        najít na ten den alternativu.
                        """,
                        """
                        Stimate/Stimată {displayName},

                        Ne pare rău — operatorul nu a putut confirma cererea dumneavoastră {reference}
                        pentru {excursion} din {date}. {note}

                        Nu s-a încasat nimic. Celelalte rezervări nu sunt afectate — și vă ajutăm cu drag
                        să găsiți o alternativă pentru ziua respectivă.
                        """,
                        """
                        Kedves {displayName}!

                        Sajnáljuk — a szervező nem tudta megerősíteni a(z) {reference} kérelmét a(z)
                        {excursion} programra ({date}). {note}

                        Semmit nem vontunk le. Többi foglalását ez nem érinti — és örömmel segítünk
                        alternatívát találni arra a napra.
                        """,
                        """
                        Chère/Cher {displayName},

                        Nous sommes désolés — l'opérateur n'a pas pu confirmer votre demande {reference}
                        pour {excursion} le {date}. {note}

                        Rien n'a été débité. Vos autres réservations ne sont pas concernées — et nous
                        serions ravis de vous aider à trouver une alternative pour ce jour-là.
                        """));
    }
}
