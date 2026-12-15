package com.example.demo.email.domain.template.defaults;

import static com.example.demo.email.domain.template.EmailTranslations.of;

import com.example.demo.email.domain.template.TemplateCopy;

/**
 * The built-in copy for {@code SUPPLIER_CANCELLATION} — the stand-down notice to a company whose service
 * was called off after they already held the booking.
 *
 * <p>A {@code SUPPLIER} template, so it always renders in English at send time — a reservation inbox has
 * no language preference of its own. The other eleven translations are still filled, same policy as the
 * staff alert: audience is a policy, not a permanent fact.
 *
 * <p>Operational and unambiguous on purpose: the one thing this mail must achieve is that no driver or
 * boat turns up for a service nobody is taking. The money comes second, pre-composed into
 * {@code {settlement}} because which lines exist depends on the figures.
 *
 * <p>Placeholders: {@code {companyName}}, {@code {reference}}, {@code {settlement}}.
 */
final class SupplierCancellationDefault {

    private SupplierCancellationDefault() {
    }

    static TemplateCopy copy() {
        return new TemplateCopy(
                of(
                        "Cancelled — do not dispatch: booking {reference}",
                        "Storniert — nicht durchführen: Buchung {reference}",
                        "Отменено — не выезжать: бронирование {reference}",
                        "Annullato — non partire: prenotazione {reference}",
                        "Geannuleerd — niet uitvoeren: boeking {reference}",
                        "Anulowano — nie realizować: rezerwacja {reference}",
                        "Скасовано — не виїжджати: бронювання {reference}",
                        "Cancelado — no realizar el servicio: reserva {reference}",
                        "Zrušeno — neprovádět: rezervace {reference}",
                        "Anulat — nu efectuați serviciul: rezervarea {reference}",
                        "Lemondva — ne induljanak el: foglalás {reference}",
                        "Annulé — ne pas assurer le service : réservation {reference}"),
                of(
                        """
                        Dear {companyName},

                        The service under booking {reference} has been cancelled. Please stand down — no
                        traveller will be taking it, so do not dispatch a vehicle, boat or guide for it.

                        {settlement}

                        If your team had already made arrangements for this booking, please make sure the
                        cancellation reaches them.
                        """,
                        """
                        Sehr geehrtes Team von {companyName},

                        die Leistung zur Buchung {reference} wurde storniert. Bitte führen Sie sie nicht
                        durch — es wird niemand teilnehmen, also disponieren Sie weder Fahrzeug noch Boot
                        noch Guide dafür.

                        {settlement}

                        Falls Ihr Team für diese Buchung bereits Vorkehrungen getroffen hat, geben Sie die
                        Stornierung bitte weiter.
                        """,
                        """
                        Уважаемая команда {companyName},

                        услуга по бронированию {reference} отменена. Просим не выполнять её — никто не
                        приедет, поэтому не направляйте транспорт, судно или гида.

                        {settlement}

                        Если ваша команда уже готовилась к этому бронированию, пожалуйста, передайте ей
                        информацию об отмене.
                        """,
                        """
                        Gentile team di {companyName},

                        il servizio della prenotazione {reference} è stato annullato. Vi preghiamo di non
                        effettuarlo — nessun viaggiatore parteciperà, quindi non inviate veicoli,
                        imbarcazioni o guide.

                        {settlement}

                        Se il vostro team aveva già preso accordi per questa prenotazione, assicuratevi che
                        l'annullamento gli venga comunicato.
                        """,
                        """
                        Beste team van {companyName},

                        De dienst onder boeking {reference} is geannuleerd. Voer deze niet uit — er komt
                        niemand, stuur er dus geen voertuig, boot of gids op af.

                        {settlement}

                        Had uw team al voorbereidingen getroffen voor deze boeking, geef de annulering dan
                        alstublieft door.
                        """,
                        """
                        Szanowny zespole {companyName},

                        usługa w ramach rezerwacji {reference} została anulowana. Prosimy jej nie
                        realizować — nikt się nie stawi, więc nie wysyłajcie pojazdu, łodzi ani przewodnika.

                        {settlement}

                        Jeśli Wasz zespół poczynił już przygotowania do tej rezerwacji, przekażcie mu
                        proszę informację o anulowaniu.
                        """,
                        """
                        Шановна командо {companyName},

                        послугу за бронюванням {reference} скасовано. Просимо не виконувати її — ніхто не
                        приїде, тож не направляйте транспорт, судно чи гіда.

                        {settlement}

                        Якщо ваша команда вже готувалася до цього бронювання, будь ласка, передайте їй
                        інформацію про скасування.
                        """,
                        """
                        Estimado equipo de {companyName}:

                        El servicio de la reserva {reference} ha sido cancelado. No lo realicen — ningún
                        viajero asistirá, así que no envíen vehículo, embarcación ni guía.

                        {settlement}

                        Si su equipo ya había hecho preparativos para esta reserva, asegúrense de que les
                        llegue la cancelación.
                        """,
                        """
                        Vážený týme {companyName},

                        služba u rezervace {reference} byla zrušena. Neprovádějte ji prosím — nikdo se
                        nedostaví, neposílejte tedy vozidlo, loď ani průvodce.

                        {settlement}

                        Pokud už váš tým pro tuto rezervaci něco zařídil, předejte mu prosím informaci o
                        zrušení.
                        """,
                        """
                        Stimată echipă {companyName},

                        Serviciul aferent rezervării {reference} a fost anulat. Vă rugăm să nu îl
                        efectuați — nu va participa nimeni, așa că nu trimiteți vehicul, ambarcațiune sau
                        ghid.

                        {settlement}

                        Dacă echipa dumneavoastră făcuse deja pregătiri pentru această rezervare, asigurați-vă
                        că anularea ajunge la ea.
                        """,
                        """
                        Tisztelt {companyName} csapat!

                        A(z) {reference} foglaláshoz tartozó szolgáltatást lemondták. Kérjük, ne
                        teljesítsék — senki nem vesz részt rajta, ezért ne indítsanak járművet, hajót vagy
                        idegenvezetőt.

                        {settlement}

                        Ha csapatuk már készült erre a foglalásra, kérjük, adják tovább a lemondás hírét.
                        """,
                        """
                        Chère équipe de {companyName},

                        La prestation de la réservation {reference} a été annulée. Merci de ne pas
                        l'assurer — aucun voyageur ne s'y présentera, n'envoyez donc ni véhicule, ni
                        bateau, ni guide.

                        {settlement}

                        Si votre équipe avait déjà pris des dispositions pour cette réservation, veillez à
                        ce que l'annulation lui parvienne.
                        """));
    }
}
