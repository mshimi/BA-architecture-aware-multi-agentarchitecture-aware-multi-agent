package com.example.demo.email.domain.template.defaults;

import static com.example.demo.email.domain.template.EmailTranslations.of;

import com.example.demo.email.domain.template.TemplateCopy;

/**
 * The built-in copy for {@code MEETING_POINT_CHANGED} — where the group now forms.
 *
 * <p>States the point as it now stands, like the pickup mail states its time: the customer holding the old
 * square must be able to tell that this replaces it, which is why the reference is in the subject. Only
 * customers who actually go to a meeting point receive it — the aggregate refuses the change while a pickup
 * stands, so "you are being collected anyway" wording is not needed.
 *
 * <p>Placeholders: {@code {displayName}}, {@code {reference}}, {@code {meetingPoint}}.
 */
final class MeetingPointChangedDefault {

    private MeetingPointChangedDefault() {
    }

    static TemplateCopy copy() {
        return new TemplateCopy(
                of(
                        "Your meeting point for {reference} has changed",
                        "Dein Treffpunkt für {reference} hat sich geändert",
                        "Место встречи по брони {reference} изменилось",
                        "Il punto di ritrovo per {reference} è cambiato",
                        "Je verzamelpunt voor {reference} is gewijzigd",
                        "Twoje miejsce zbiórki dla {reference} uległo zmianie",
                        "Місце зустрічі за бронюванням {reference} змінилося",
                        "Tu punto de encuentro para {reference} ha cambiado",
                        "Místo srazu k rezervaci {reference} se změnilo",
                        "Punctul de întâlnire pentru {reference} s-a schimbat",
                        "A találkozási pont megváltozott a(z) {reference} foglaláshoz",
                        "Votre point de rencontre pour {reference} a changé"),
                of(
                        """
                        Hello {displayName},

                        The meeting point for your booking {reference} has moved. Please go to:

                        {meetingPoint}

                        Everything else about your trip stays the same. If anything changes again, we will email you.
                        """,
                        """
                        Hallo {displayName},

                        der Treffpunkt für deine Buchung {reference} wurde verlegt. Bitte komm zu:

                        {meetingPoint}

                        Alles andere an deinem Ausflug bleibt unverändert. Sollte sich erneut etwas ändern, melden wir uns per E-Mail.
                        """,
                        """
                        Здравствуйте, {displayName}!

                        Место встречи по вашей брони {reference} изменилось. Пожалуйста, приходите сюда:

                        {meetingPoint}

                        Всё остальное в вашей поездке остаётся без изменений. Если что-то изменится ещё раз, мы напишем вам.
                        """,
                        """
                        Ciao {displayName},

                        il punto di ritrovo per la tua prenotazione {reference} è stato spostato. Ti aspettiamo qui:

                        {meetingPoint}

                        Tutto il resto della tua escursione resta invariato. Se qualcosa cambia di nuovo, ti scriveremo.
                        """,
                        """
                        Hallo {displayName},

                        het verzamelpunt voor je boeking {reference} is verplaatst. Kom alsjeblieft naar:

                        {meetingPoint}

                        Al het andere aan je excursie blijft hetzelfde. Verandert er opnieuw iets, dan mailen we je.
                        """,
                        """
                        Cześć {displayName},

                        miejsce zbiórki dla Twojej rezerwacji {reference} zostało przeniesione. Przyjdź proszę tutaj:

                        {meetingPoint}

                        Wszystko inne w Twojej wycieczce pozostaje bez zmian. Jeśli coś się znowu zmieni, napiszemy.
                        """,
                        """
                        Вітаємо, {displayName}!

                        Місце зустрічі за вашим бронюванням {reference} змінилося. Будь ласка, приходьте сюди:

                        {meetingPoint}

                        Усе інше у вашій екскурсії залишається незмінним. Якщо щось зміниться ще раз, ми вам напишемо.
                        """,
                        """
                        Hola {displayName}:

                        El punto de encuentro de tu reserva {reference} se ha trasladado. Por favor, acude a:

                        {meetingPoint}

                        Todo lo demás de tu excursión sigue igual. Si algo vuelve a cambiar, te escribiremos.
                        """,
                        """
                        Dobrý den, {displayName},

                        místo srazu k vaší rezervaci {reference} bylo přesunuto. Přijďte prosím sem:

                        {meetingPoint}

                        Vše ostatní na vašem výletě zůstává beze změny. Pokud se něco znovu změní, napíšeme vám.
                        """,
                        """
                        Bună, {displayName},

                        punctul de întâlnire pentru rezervarea ta {reference} a fost mutat. Te rugăm să vii la:

                        {meetingPoint}

                        Tot restul excursiei tale rămâne neschimbat. Dacă se mai schimbă ceva, îți scriem.
                        """,
                        """
                        Szia {displayName},

                        a találkozási pont a(z) {reference} foglalásodhoz áthelyeződött. Kérünk, gyere ide:

                        {meetingPoint}

                        A kirándulásod minden más részlete változatlan. Ha újra változik valami, írunk.
                        """,
                        """
                        Bonjour {displayName},

                        le point de rencontre de votre réservation {reference} a été déplacé. Merci de vous rendre à :

                        {meetingPoint}

                        Tout le reste de votre excursion demeure inchangé. Si quelque chose change à nouveau, nous vous écrirons.
                        """));
    }
}
