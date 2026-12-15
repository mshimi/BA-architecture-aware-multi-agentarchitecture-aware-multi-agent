package com.example.demo.email.domain.template.defaults;

import static com.example.demo.email.domain.template.EmailTranslations.of;

import com.example.demo.email.domain.template.TemplateCopy;

/**
 * The built-in copy for {@code SUPPLIER_BOOKING_REQUEST} — a customer wants an on-request excursion and the
 * company must say yes or no before {@code {answerUntil}}. Sent to the reservation inbox; in v1 the answer
 * travels back by replying to this mail and ops enters it (admin-mediated —
 * docs/features/on-request-booking.md §6.6).
 *
 * <p>A {@code SUPPLIER} template, so it renders in English at send time; the other eleven translations are
 * still filled, same policy as the cancellation notice.
 *
 * <p>Placeholders: {@code {companyName}}, {@code {reference}}, {@code {excursion}}, {@code {date}},
 * {@code {timeSlot}}, {@code {party}}, {@code {answerUntil}}.
 */
final class SupplierBookingRequestDefault {

    private SupplierBookingRequestDefault() {
    }

    static TemplateCopy copy() {
        return new TemplateCopy(
                of(
                        "Booking request — please confirm {reference} by {answerUntil}",
                        "Buchungsanfrage — bitte {reference} bis {answerUntil} bestätigen",
                        "Запрос на бронирование — подтвердите {reference} до {answerUntil}",
                        "Richiesta di prenotazione — confermare {reference} entro {answerUntil}",
                        "Boekingsaanvraag — bevestig {reference} vóór {answerUntil}",
                        "Zapytanie o rezerwację — potwierdź {reference} do {answerUntil}",
                        "Запит на бронювання — підтвердьте {reference} до {answerUntil}",
                        "Solicitud de reserva — confirme {reference} antes de {answerUntil}",
                        "Žádost o rezervaci — potvrďte {reference} do {answerUntil}",
                        "Cerere de rezervare — confirmați {reference} până la {answerUntil}",
                        "Foglalási kérelem — erősítse meg: {reference}, határidő {answerUntil}",
                        "Demande de réservation — confirmez {reference} avant {answerUntil}"),
                of(
                        """
                        Dear {companyName},

                        A customer has requested the following booking, which needs your confirmation:

                        Reference: {reference}
                        Excursion: {excursion}
                        Date and time: {date} at {timeSlot}
                        Party: {party}

                        Please reply to this email with ACCEPT or DECLINE by {answerUntil}. The customer
                        has not paid yet — payment is only collected after your confirmation. If we do not
                        hear from you by then, the request expires and the customer is informed.
                        """,
                        """
                        Sehr geehrtes Team von {companyName},

                        ein Kunde hat folgende Buchung angefragt, die Ihre Bestätigung benötigt:

                        Referenz: {reference}
                        Ausflug: {excursion}
                        Datum und Uhrzeit: {date} um {timeSlot}
                        Gruppe: {party}

                        Bitte antworten Sie bis {answerUntil} auf diese E-Mail mit ANNEHMEN oder ABLEHNEN.
                        Der Kunde hat noch nicht bezahlt — die Zahlung erfolgt erst nach Ihrer
                        Bestätigung. Ohne Antwort verfällt die Anfrage und der Kunde wird informiert.
                        """,
                        """
                        Уважаемая команда {companyName},

                        клиент запросил следующее бронирование, которое требует вашего подтверждения:

                        Референс: {reference}
                        Экскурсия: {excursion}
                        Дата и время: {date}, {timeSlot}
                        Группа: {party}

                        Пожалуйста, ответьте на это письмо ПРИНЯТЬ или ОТКЛОНИТЬ до {answerUntil}. Клиент
                        ещё не платил — оплата взимается только после вашего подтверждения. Без ответа
                        запрос истекает, и клиент получает уведомление.
                        """,
                        """
                        Gentile team di {companyName},

                        un cliente ha richiesto la seguente prenotazione, che richiede la vostra conferma:

                        Riferimento: {reference}
                        Escursione: {excursion}
                        Data e ora: {date} alle {timeSlot}
                        Gruppo: {party}

                        Rispondete a questa email con ACCETTA o RIFIUTA entro {answerUntil}. Il cliente
                        non ha ancora pagato — il pagamento viene incassato solo dopo la vostra conferma.
                        Senza risposta la richiesta scade e il cliente viene informato.
                        """,
                        """
                        Beste team van {companyName},

                        Een klant heeft de volgende boeking aangevraagd, die uw bevestiging nodig heeft:

                        Referentie: {reference}
                        Excursie: {excursion}
                        Datum en tijd: {date} om {timeSlot}
                        Gezelschap: {party}

                        Antwoord vóór {answerUntil} op deze e-mail met ACCEPTEREN of AFWIJZEN. De klant
                        heeft nog niet betaald — de betaling wordt pas geïnd na uw bevestiging. Zonder
                        antwoord vervalt de aanvraag en wordt de klant geïnformeerd.
                        """,
                        """
                        Szanowny zespole {companyName},

                        klient poprosił o następującą rezerwację, która wymaga Waszego potwierdzenia:

                        Referencja: {reference}
                        Wycieczka: {excursion}
                        Data i godzina: {date}, {timeSlot}
                        Grupa: {party}

                        Odpowiedzcie na tę wiadomość AKCEPTUJĘ lub ODRZUCAM do {answerUntil}. Klient
                        jeszcze nie zapłacił — płatność jest pobierana dopiero po Waszym potwierdzeniu.
                        Bez odpowiedzi zapytanie wygasa, a klient zostaje poinformowany.
                        """,
                        """
                        Шановна командо {companyName},

                        клієнт запросив таке бронювання, яке потребує вашого підтвердження:

                        Референс: {reference}
                        Екскурсія: {excursion}
                        Дата і час: {date}, {timeSlot}
                        Група: {party}

                        Будь ласка, дайте відповідь на цей лист ПРИЙНЯТИ або ВІДХИЛИТИ до {answerUntil}.
                        Клієнт ще не платив — оплата стягується лише після вашого підтвердження. Без
                        відповіді запит спливає, і клієнта буде поінформовано.
                        """,
                        """
                        Estimado equipo de {companyName}:

                        Un cliente ha solicitado la siguiente reserva, que necesita su confirmación:

                        Referencia: {reference}
                        Excursión: {excursion}
                        Fecha y hora: {date} a las {timeSlot}
                        Grupo: {party}

                        Respondan a este correo con ACEPTAR o RECHAZAR antes de {answerUntil}. El cliente
                        aún no ha pagado — el pago solo se cobra tras su confirmación. Sin respuesta, la
                        solicitud caduca y se informa al cliente.
                        """,
                        """
                        Vážený týme {companyName},

                        zákazník požádal o následující rezervaci, která vyžaduje vaše potvrzení:

                        Reference: {reference}
                        Výlet: {excursion}
                        Datum a čas: {date} v {timeSlot}
                        Skupina: {party}

                        Odpovězte prosím na tento e-mail PŘIJMOUT nebo ODMÍTNOUT do {answerUntil}.
                        Zákazník zatím neplatil — platba se strhává až po vašem potvrzení. Bez odpovědi
                        žádost propadá a zákazník je informován.
                        """,
                        """
                        Stimată echipă {companyName},

                        Un client a solicitat următoarea rezervare, care necesită confirmarea
                        dumneavoastră:

                        Referință: {reference}
                        Excursie: {excursion}
                        Data și ora: {date} la {timeSlot}
                        Grup: {party}

                        Vă rugăm să răspundeți la acest e-mail cu ACCEPT sau REFUZ până la {answerUntil}.
                        Clientul nu a plătit încă — plata se încasează doar după confirmarea
                        dumneavoastră. Fără răspuns, cererea expiră, iar clientul este informat.
                        """,
                        """
                        Tisztelt {companyName} csapat!

                        Egy ügyfél az alábbi foglalást kérte, amely az Önök megerősítését igényli:

                        Referencia: {reference}
                        Kirándulás: {excursion}
                        Dátum és időpont: {date}, {timeSlot}
                        Csoport: {party}

                        Kérjük, válaszoljanak erre a levélre ELFOGADOM vagy ELUTASÍTOM szöveggel
                        {answerUntil}-ig. Az ügyfél még nem fizetett — a fizetésre csak az Önök
                        megerősítése után kerül sor. Válasz hiányában a kérelem lejár, és az ügyfelet
                        értesítjük.
                        """,
                        """
                        Chère équipe de {companyName},

                        Un client a demandé la réservation suivante, qui nécessite votre confirmation :

                        Référence : {reference}
                        Excursion : {excursion}
                        Date et heure : {date} à {timeSlot}
                        Groupe : {party}

                        Merci de répondre à cet e-mail par ACCEPTER ou REFUSER avant {answerUntil}. Le
                        client n'a pas encore payé — le paiement n'est encaissé qu'après votre
                        confirmation. Sans réponse, la demande expire et le client en est informé.
                        """));
    }
}
