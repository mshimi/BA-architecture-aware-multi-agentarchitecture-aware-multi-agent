package com.example.demo.email.domain.template.defaults;

import static com.example.demo.email.domain.template.EmailTranslations.of;

import com.example.demo.email.domain.template.TemplateCopy;

/**
 * The built-in copy for {@code PICKUP_DETAILS} — when and where the customer is collected.
 *
 * <p>Sent on the first announcement AND on every correction, so the wording must read correctly either way:
 * it states the time as it now stands rather than as news. A customer holding an earlier time has to be able
 * to tell that this one replaces it, which is why the reference is in the subject.
 *
 * <p>{@code {pickupAt}} arrives already formatted, in the recipient's language and in Hurghada's wall time —
 * the listener is the only thing that knows the timezone, so the template never formats a date.
 *
 * <p>Placeholders: {@code {displayName}}, {@code {reference}}, {@code {pickupPoint}}, {@code {pickupAt}}.
 */
final class PickupDetailsDefault {

    private PickupDetailsDefault() {
    }

    static TemplateCopy copy() {
        return new TemplateCopy(
                of(
                        "Your pickup for {reference}",
                        "Deine Abholung für {reference}",
                        "Ваш трансфер по брони {reference}",
                        "Il tuo transfer per {reference}",
                        "Je ophaalmoment voor {reference}",
                        "Twój odbiór dla {reference}",
                        "Ваш трансфер за бронюванням {reference}",
                        "Tu recogida para {reference}",
                        "Vaše vyzvednutí k rezervaci {reference}",
                        "Preluarea ta pentru {reference}",
                        "A felvételed a(z) {reference} foglaláshoz",
                        "Votre prise en charge pour {reference}"),
                of(
                        """
                        Hello {displayName},

                        Here are your pickup details for booking {reference}:

                        When: {pickupAt}
                        Where: {pickupPoint}

                        Please be ready a few minutes early. If anything changes, we will email you again.
                        """,
                        """
                        Hallo {displayName},

                        hier sind deine Abholdaten für die Buchung {reference}:

                        Wann: {pickupAt}
                        Wo: {pickupPoint}

                        Bitte sei ein paar Minuten früher bereit. Sollte sich etwas ändern, melden wir uns erneut per E-Mail.
                        """,
                        """
                        Здравствуйте, {displayName}!

                        Данные вашего трансфера по брони {reference}:

                        Когда: {pickupAt}
                        Где: {pickupPoint}

                        Пожалуйста, будьте готовы за несколько минут до указанного времени. Если что-то изменится, мы напишем ещё раз.
                        """,
                        """
                        Ciao {displayName},

                        ecco i dettagli del transfer per la prenotazione {reference}:

                        Quando: {pickupAt}
                        Dove: {pickupPoint}

                        Ti chiediamo di farti trovare pronto qualche minuto prima. Se qualcosa cambia, ti scriveremo di nuovo.
                        """,
                        """
                        Hallo {displayName},

                        dit zijn je ophaalgegevens voor boeking {reference}:

                        Wanneer: {pickupAt}
                        Waar: {pickupPoint}

                        Sta een paar minuten van tevoren klaar. Verandert er iets, dan mailen we je opnieuw.
                        """,
                        """
                        Cześć {displayName},

                        oto szczegóły odbioru dla rezerwacji {reference}:

                        Kiedy: {pickupAt}
                        Gdzie: {pickupPoint}

                        Prosimy o gotowość kilka minut wcześniej. Jeśli coś się zmieni, napiszemy ponownie.
                        """,
                        """
                        Вітаємо, {displayName}!

                        Деталі вашого трансферу за бронюванням {reference}:

                        Коли: {pickupAt}
                        Де: {pickupPoint}

                        Будь ласка, будьте готові за кілька хвилин до вказаного часу. Якщо щось зміниться, ми напишемо ще раз.
                        """,
                        """
                        Hola {displayName}:

                        Estos son los datos de tu recogida para la reserva {reference}:

                        Cuándo: {pickupAt}
                        Dónde: {pickupPoint}

                        Te pedimos que estés listo unos minutos antes. Si algo cambia, volveremos a escribirte.
                        """,
                        """
                        Dobrý den, {displayName},

                        zde jsou údaje k vyzvednutí u rezervace {reference}:

                        Kdy: {pickupAt}
                        Kde: {pickupPoint}

                        Buďte prosím připraveni pár minut předem. Pokud se něco změní, napíšeme vám znovu.
                        """,
                        """
                        Bună, {displayName},

                        acestea sunt detaliile preluării pentru rezervarea {reference}:

                        Când: {pickupAt}
                        Unde: {pickupPoint}

                        Te rugăm să fii gata cu câteva minute înainte. Dacă se schimbă ceva, îți scriem din nou.
                        """,
                        """
                        Szia {displayName},

                        itt vannak a felvétel részletei a(z) {reference} foglaláshoz:

                        Mikor: {pickupAt}
                        Hol: {pickupPoint}

                        Kérünk, állj készen néhány perccel korábban. Ha bármi változik, újra írunk.
                        """,
                        """
                        Bonjour {displayName},

                        voici les détails de votre prise en charge pour la réservation {reference} :

                        Quand : {pickupAt}
                        Où : {pickupPoint}

                        Merci d'être prêt quelques minutes à l'avance. En cas de changement, nous vous écrirons de nouveau.
                        """));
    }
}
