package com.example.demo.content.internal.domain.pages.transferspage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The transfers page <strong>"why book with us"</strong> section — modelled after the home page {@code HowItWorks}
 * block: a section {@code eyebrow} / {@code headline} / {@code intro}, a list of {@link Reason} cards, and a closing
 * {@link Assurance} bar. Its stable {@link #key()} is {@code "why"}; the whole section toggles via {@code visible}; each
 * reason carries a frontend {@code iconKey} plus translatable copy. {@link #defaults()} fills every language.
 */
public record TransfersWhy(String key, boolean visible, Translated<String> eyebrow, Translated<String> headline,
        Translated<String> intro, List<Reason> reasons, Assurance assurance) implements Section {

    /** The stable section key for the why-book-with-us block. */
    public static final String KEY = "why";

    /**
     * One reason card — a frontend {@code iconKey} (e.g. {@code "plane"}) and translatable {@code title} / {@code body}.
     * Cards live in a list on the section, so they can be added, removed and reordered at runtime.
     */
    public record Reason(String iconKey, Translated<String> title, Translated<String> body) {
    }

    /** The closing assurance bar — a frontend {@code iconKey} plus a translatable {@code title} + {@code body}. */
    public record Assurance(String iconKey, Translated<String> title, Translated<String> body) {
    }

    /** The built-in default section — shown, four reason cards + the assurance bar, copy in every language. */
    public static TransfersWhy defaults() {
        return new TransfersWhy(
                KEY,
                true,
                Translations.of("Why book with us",
                        "Warum bei uns buchen",
                        "Почему стоит бронировать у нас",
                        "Perché prenotare con noi",
                        "Waarom bij ons boeken",
                        "Dlaczego warto rezerwować u nas",
                        "Чому варто бронювати в нас",
                        "Por qué reservar con nosotros",
                        "Proč rezervovat u nás",
                        "De ce să rezervi cu noi",
                        "Miért nálunk foglalj",
                        "Pourquoi réserver avec nous"),
                Translations.of("Your transfer, timed to your flight",
                        "Ihr Transfer, abgestimmt auf Ihren Flug",
                        "Ваш трансфер, подстроенный под ваш рейс",
                        "Il tuo transfer, sincronizzato con il tuo volo",
                        "Je transfer, afgestemd op je vlucht",
                        "Twój transfer dopasowany do Twojego lotu",
                        "Ваш трансфер, узгоджений із вашим рейсом",
                        "Tu traslado, sincronizado con tu vuelo",
                        "Váš transfer sladěný s vaším letem",
                        "Transferul tău, sincronizat cu zborul tău",
                        "A transzfered a járatodhoz igazítva",
                        "Votre transfert, calé sur votre vol"),
                Translations.of(
                        "We watch the flight you booked and organise your ride around it — so someone is always waiting when you land, and plans can change without the stress.",
                        "Wir behalten Ihren gebuchten Flug im Blick und richten Ihre Fahrt danach aus – so wartet immer jemand, wenn Sie landen, und Pläne können sich stressfrei ändern.",
                        "Мы следим за вашим забронированным рейсом и подстраиваем поездку под него — чтобы вас всегда встречали при посадке, а планы можно было менять без стресса.",
                        "Teniamo d'occhio il volo che hai prenotato e organizziamo il transfer di conseguenza — così qualcuno ti aspetta sempre all'atterraggio e i piani possono cambiare senza stress.",
                        "We houden je geboekte vlucht in de gaten en stemmen je rit daarop af — zodat er altijd iemand klaarstaat als je landt, en plannen zonder stress kunnen veranderen.",
                        "Śledzimy Twój zarezerwowany lot i organizujemy przejazd wokół niego — dzięki temu ktoś zawsze czeka, gdy lądujesz, a plany mogą się zmieniać bez stresu.",
                        "Ми стежимо за вашим заброньованим рейсом і підлаштовуємо поїздку під нього — тож вас завжди зустрічають після прильоту, а плани можна змінювати без стресу.",
                        "Vigilamos el vuelo que reservaste y organizamos tu traslado en torno a él: así siempre hay alguien esperándote al aterrizar y los planes pueden cambiar sin estrés.",
                        "Sledujeme váš rezervovaný let a přizpůsobíme mu vaši jízdu — takže na vás při přistání vždy někdo čeká a plány se mohou měnit bez stresu.",
                        "Urmărim zborul pe care l-ai rezervat și îți organizăm transferul în funcție de el — astfel cineva te așteaptă mereu la aterizare, iar planurile se pot schimba fără stres.",
                        "Figyeljük a lefoglalt járatodat, és ahhoz igazítjuk a fuvarodat — így mindig vár rád valaki, amikor landolsz, és a tervek stressz nélkül változhatnak.",
                        "Nous surveillons le vol que vous avez réservé et organisons votre trajet en fonction — ainsi quelqu'un vous attend toujours à l'atterrissage, et les plans peuvent changer sans stress."),
                List.of(
                        new Reason("plane",
                                Translations.of("We follow your flight",
                                        "Wir verfolgen Ihren Flug",
                                        "Мы следим за вашим рейсом",
                                        "Seguiamo il tuo volo",
                                        "We volgen je vlucht",
                                        "Śledzimy Twój lot",
                                        "Ми стежимо за вашим рейсом",
                                        "Seguimos tu vuelo",
                                        "Sledujeme váš let",
                                        "Îți urmărim zborul",
                                        "Követjük a járatod",
                                        "Nous suivons votre vol"),
                                Translations.of(
                                        "We track the flight you booked and organise your ride around it. If your arrival lands early or runs late, your driver's pickup time moves with it — automatically.",
                                        "Wir verfolgen den von Ihnen gebuchten Flug und richten Ihre Fahrt danach aus. Landet Ihre Ankunft früher oder später, verschiebt sich die Abholzeit Ihres Fahrers automatisch mit.",
                                        "Мы отслеживаем забронированный вами рейс и подстраиваем под него поездку. Если рейс прилетает раньше или задерживается, время подачи машины меняется автоматически.",
                                        "Monitoriamo il volo che hai prenotato e organizziamo il transfer di conseguenza. Se atterri in anticipo o in ritardo, l'orario di prelievo del tuo autista si adatta — automaticamente.",
                                        "We volgen de vlucht die je hebt geboekt en stemmen je rit daarop af. Landt je vlucht vroeger of later, dan schuift de ophaaltijd van je chauffeur automatisch mee.",
                                        "Śledzimy zarezerwowany przez Ciebie lot i dopasowujemy do niego przejazd. Jeśli samolot wyląduje wcześniej lub z opóźnieniem, godzina odbioru przez kierowcę zmienia się automatycznie.",
                                        "Ми відстежуємо заброньований вами рейс і підлаштовуємо під нього поїздку. Якщо літак прилітає раніше або із запізненням, час подачі водія змінюється автоматично.",
                                        "Seguimos el vuelo que reservaste y organizamos tu traslado en torno a él. Si tu llegada se adelanta o se retrasa, la hora de recogida de tu conductor se ajusta automáticamente.",
                                        "Sledujeme let, který jste si rezervovali, a přizpůsobíme mu vaši jízdu. Pokud přiletíte dříve nebo se zpozdíte, čas vyzvednutí řidičem se automaticky posune.",
                                        "Urmărim zborul pe care l-ai rezervat și îți organizăm transferul în funcție de el. Dacă aterizezi mai devreme sau mai târziu, ora de preluare a șoferului se ajustează automat.",
                                        "Követjük az általad lefoglalt járatot, és ahhoz igazítjuk a fuvarod. Ha korábban vagy később érkezel, a sofőr felvételi ideje automatikusan ezzel együtt mozdul.",
                                        "Nous suivons le vol que vous avez réservé et organisons votre trajet en fonction. Si votre arrivée est en avance ou en retard, l'heure de prise en charge de votre chauffeur s'ajuste automatiquement.")),
                        new Reason("clock",
                                Translations.of("We know what time means",
                                        "Wir wissen, was Zeit bedeutet",
                                        "Мы знаем цену времени",
                                        "Sappiamo cosa significa il tempo",
                                        "Wij weten wat tijd betekent",
                                        "Wiemy, co znaczy czas",
                                        "Ми знаємо ціну часу",
                                        "Sabemos lo que significa el tiempo",
                                        "Víme, co znamená čas",
                                        "Știm ce înseamnă timpul",
                                        "Tudjuk, mit jelent az idő",
                                        "Nous savons ce que le temps signifie"),
                                Translations.of(
                                        "Being on time is the whole job. Your driver is ready the moment you step out — no queues, no waiting, no wondering where your ride is.",
                                        "Pünktlichkeit ist die ganze Aufgabe. Ihr Fahrer ist bereit, sobald Sie heraustreten – keine Warteschlangen, kein Warten, kein Rätselraten, wo Ihre Fahrt ist.",
                                        "Пунктуальность — это вся суть работы. Ваш водитель готов, как только вы выходите — никаких очередей, ожидания и вопросов, где ваша машина.",
                                        "Essere puntuali è tutto il nostro lavoro. Il tuo autista è pronto nel momento in cui esci — niente code, niente attese, nessun dubbio su dove sia il tuo transfer.",
                                        "Op tijd zijn is het hele werk. Je chauffeur staat klaar zodra je naar buiten komt — geen rijen, geen wachten, geen twijfel waar je rit is.",
                                        "Punktualność to cała nasza praca. Twój kierowca jest gotowy w chwili, gdy wychodzisz — bez kolejek, bez czekania, bez zastanawiania się, gdzie jest Twój przejazd.",
                                        "Пунктуальність — це вся суть роботи. Ваш водій готовий тієї миті, коли ви виходите — без черг, очікування та здогадок, де ваша поїздка.",
                                        "Ser puntual es todo el trabajo. Tu conductor está listo en cuanto sales — sin colas, sin esperas, sin preguntarte dónde está tu traslado.",
                                        "Přesnost je celá naše práce. Váš řidič je připraven ve chvíli, kdy vyjdete — žádné fronty, žádné čekání, žádné hádání, kde je váš odvoz.",
                                        "Punctualitatea este toată treaba. Șoferul tău este pregătit în clipa în care ieși — fără cozi, fără așteptare, fără să te întrebi unde e transferul tău.",
                                        "A pontosság a lényeg. A sofőröd készen áll, amint kilépsz — sorban állás, várakozás és találgatás nélkül, hol a fuvarod.",
                                        "La ponctualité, c'est tout le métier. Votre chauffeur est prêt dès que vous sortez — sans file d'attente, sans attente, sans vous demander où est votre trajet.")),
                        new Reason("calendar-clock",
                                Translations.of("Change your pickup anytime",
                                        "Ändern Sie Ihre Abholung jederzeit",
                                        "Меняйте место и время подачи в любой момент",
                                        "Modifica il tuo prelievo quando vuoi",
                                        "Wijzig je ophaalmoment wanneer je wilt",
                                        "Zmień odbiór w dowolnym momencie",
                                        "Змінюйте час і місце подачі будь-коли",
                                        "Cambia tu recogida cuando quieras",
                                        "Změňte vyzvednutí kdykoli",
                                        "Schimbă preluarea oricând",
                                        "Módosítsd a felvételt bármikor",
                                        "Modifiez votre prise en charge à tout moment"),
                                Translations.of(
                                        "Plans shift. Update your pickup time or place whenever you need, right up to the day you travel — in a couple of taps.",
                                        "Pläne ändern sich. Aktualisieren Sie Abholzeit oder -ort, wann immer nötig, bis zum Reisetag – mit wenigen Fingertipps.",
                                        "Планы меняются. Обновляйте время или место подачи, когда нужно, вплоть до дня поездки — в пару касаний.",
                                        "I piani cambiano. Aggiorna l'orario o il luogo di prelievo quando ti serve, fino al giorno del viaggio — con un paio di tocchi.",
                                        "Plannen veranderen. Pas je ophaaltijd of -plek aan wanneer nodig, tot op de dag van je reis — met een paar tikken.",
                                        "Plany się zmieniają. Zaktualizuj godzinę lub miejsce odbioru, kiedy potrzebujesz, aż do dnia podróży — w kilka dotknięć.",
                                        "Плани змінюються. Оновлюйте час або місце подачі, коли потрібно, аж до дня поїздки — за кілька дотиків.",
                                        "Los planes cambian. Actualiza la hora o el lugar de recogida cuando lo necesites, hasta el día del viaje — en un par de toques.",
                                        "Plány se mění. Upravte čas nebo místo vyzvednutí, kdykoli potřebujete, až do dne cesty — pár klepnutími.",
                                        "Planurile se schimbă. Actualizează ora sau locul de preluare oricând ai nevoie, până în ziua călătoriei — din câteva atingeri.",
                                        "A tervek változnak. Módosítsd a felvétel idejét vagy helyét, amikor csak kell, egészen az utazás napjáig — pár koppintással.",
                                        "Les plans changent. Modifiez l'heure ou le lieu de prise en charge quand vous le souhaitez, jusqu'au jour du voyage — en quelques touches.")),
                        new Reason("shield-check",
                                Translations.of("Cancel if plans change",
                                        "Stornieren, wenn sich Pläne ändern",
                                        "Отменяйте, если планы меняются",
                                        "Cancella se i piani cambiano",
                                        "Annuleer als plannen veranderen",
                                        "Anuluj, gdy plany się zmienią",
                                        "Скасовуйте, якщо плани змінюються",
                                        "Cancela si los planes cambian",
                                        "Zrušte, když se plány změní",
                                        "Anulează dacă planurile se schimbă",
                                        "Mondd le, ha változnak a tervek",
                                        "Annulez si vos plans changent"),
                                Translations.of(
                                        "Flight rescheduled or cancelled? Cancel your transfer free of charge. When the unexpected happens, you're never left out of pocket.",
                                        "Flug verschoben oder gestrichen? Stornieren Sie Ihren Transfer kostenlos. Wenn Unerwartetes passiert, bleiben Sie nie auf den Kosten sitzen.",
                                        "Рейс перенесли или отменили? Отмените трансфер бесплатно. Когда случается непредвиденное, вы ничего не теряете.",
                                        "Volo riprogrammato o cancellato? Cancella il tuo transfer gratuitamente. Quando succede l'imprevisto, non rimetterai mai di tasca tua.",
                                        "Vlucht verzet of geannuleerd? Annuleer je transfer kosteloos. Als er iets onverwachts gebeurt, sta jij nooit voor de kosten.",
                                        "Lot przełożony lub odwołany? Anuluj transfer bezpłatnie. Gdy zdarzy się coś nieoczekiwanego, nigdy nie stracisz pieniędzy.",
                                        "Рейс перенесли чи скасували? Скасуйте трансфер безкоштовно. Коли стається непередбачене, ви нічого не втрачаєте.",
                                        "¿Vuelo reprogramado o cancelado? Cancela tu traslado sin coste. Cuando pasa lo inesperado, nunca pones tú el dinero.",
                                        "Let přeložen nebo zrušen? Zrušte svůj transfer zdarma. Když se stane něco nečekaného, nikdy nezůstanete na nákladech sami.",
                                        "Zbor reprogramat sau anulat? Anulează transferul gratuit. Când se întâmplă neprevăzutul, nu rămâi niciodată cu paguba.",
                                        "Átütemezett vagy törölt járat? Mondd le a transzfered díjmentesen. Ha váratlan dolog történik, sosem te fizetsz.",
                                        "Vol reporté ou annulé ? Annulez votre transfert gratuitement. Quand l'imprévu survient, vous n'êtes jamais de votre poche."))),
                new Assurance("badge-check",
                        Translations.of("On time, or we make it right",
                                "Pünktlich – oder wir machen es wieder gut",
                                "Вовремя — или мы всё исправим",
                                "Puntuali, o rimediamo noi",
                                "Op tijd, of we maken het goed",
                                "Na czas albo to naprawimy",
                                "Вчасно — або ми все виправимо",
                                "Puntuales, o lo compensamos",
                                "Včas, nebo to napravíme",
                                "La timp, sau îndreptăm noi lucrurile",
                                "Időben, vagy jóvátesszük",
                                "À l'heure, ou nous y remédions"),
                        Translations.of(
                                "We monitor every inbound flight and adjust your pickup automatically — so your ride is there when you are, even when your schedule isn't.",
                                "Wir überwachen jeden ankommenden Flug und passen Ihre Abholung automatisch an – so ist Ihre Fahrt da, wenn Sie es sind, auch wenn Ihr Zeitplan es nicht ist.",
                                "Мы отслеживаем каждый прилетающий рейс и автоматически корректируем подачу — чтобы машина была на месте, когда вы прибудете, даже если расписание сбилось.",
                                "Monitoriamo ogni volo in arrivo e adattiamo automaticamente il tuo prelievo — così il tuo transfer c'è quando ci sei tu, anche quando il tuo programma non lo è.",
                                "We monitoren elke inkomende vlucht en passen je ophaalmoment automatisch aan — zodat je rit er is wanneer jij er bent, ook als je schema dat niet is.",
                                "Monitorujemy każdy przylatujący lot i automatycznie dostosowujemy odbiór — dzięki temu Twój przejazd jest na miejscu, gdy Ty jesteś, nawet gdy Twój plan nie jest.",
                                "Ми відстежуємо кожен рейс, що прибуває, і автоматично коригуємо подачу — щоб ваша поїздка була на місці, коли ви прибудете, навіть коли розклад збився.",
                                "Monitorizamos cada vuelo de llegada y ajustamos tu recogida automáticamente — así tu traslado está cuando tú estás, aunque tu horario no lo esté.",
                                "Sledujeme každý přilétající let a automaticky upravíme vaše vyzvednutí — takže váš odvoz je tu, když jste tu vy, i když váš plán ne.",
                                "Monitorizăm fiecare zbor sosit și îți ajustăm preluarea automat — astfel transferul tău e acolo când ești și tu, chiar și când programul tău nu este.",
                                "Minden érkező járatot figyelünk, és automatikusan igazítjuk a felvételed — így a fuvarod ott van, amikor te is, még akkor is, ha a menetrended nem.",
                                "Nous surveillons chaque vol entrant et ajustons automatiquement votre prise en charge — ainsi votre trajet est là quand vous l'êtes, même quand votre horaire ne l'est pas.")));
    }
}
