package com.example.demo.content.internal.domain.pages.homepage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The home page <strong>search-engine text</strong> band — a short, honest block of prose near the bottom of the
 * page that says, in plain crawlable words, what the shop sells and where: Hurghada excursions, Egypt day trips,
 * the Pyramids, Red Sea snorkelling, airport transfers. Stable {@link #key()} is {@code "seoText"}.
 *
 * <p>It exists because search engines rank <em>pages about a topic</em>, and until this section the homepage's only
 * indexable words were hero one-liners and card labels — none of which contain the phrases travellers actually
 * search ("Ausflüge Hurghada", "Egypt excursions", "Pyramids day trip"). The hero sells to a visitor who already
 * arrived; this band is written for the visitor who hasn't found us yet.
 *
 * <p>Same honesty rule as everything else in content: the defaults below state only what the storefront really
 * offers. Keyword-<em>bearing</em>, never keyword-<em>stuffed</em> — a wall of city names with no sentences around
 * them reads as spam to Google and to people, and both punish it.
 */
public record SeoText(String key, boolean visible, Translated<String> heading,
        List<Translated<String>> paragraphs) implements Section {

    /** The stable section key for the home page's search-engine text band. */
    public static final String KEY = "seoText";

    /** The built-in default — shown, two paragraphs, filled for every storefront language. */
    public static SeoText defaults() {
        return new SeoText(
                KEY,
                true,
                Translations.of("Hurghada excursions & Egypt day trips",
                        "Ausflüge in Hurghada & Tagestouren in Ägypten",
                        "Экскурсии в Хургаде и однодневные туры по Египту",
                        "Escursioni a Hurghada e gite di un giorno in Egitto",
                        "Excursies in Hurghada & dagtochten in Egypte",
                        "Wycieczki w Hurghadzie i jednodniowe wycieczki po Egipcie",
                        "Екскурсії в Хургаді та одноденні тури Єгиптом",
                        "Excursiones en Hurgada y viajes de un día por Egipto",
                        "Výlety v Hurghadě a jednodenní výlety po Egyptě",
                        "Excursii în Hurghada și excursii de o zi în Egipt",
                        "Kirándulások Hurghadán és egynapos túrák Egyiptomban",
                        "Excursions à Hurghada et excursions d'une journée en Égypte"),
                List.of(
                        Translations.of(
                                "not just tours is your local specialist for Hurghada excursions and day trips across Egypt. Snorkel the coral reefs of the Red Sea, cross the desert by quad bike, watch dolphins in the wild — or join a day tour from Hurghada to the Pyramids of Giza, Cairo or the temples of Luxor. Every experience is checked by our own team and comes with hotel pickup and instant confirmation.",
                                "not just tours ist Ihr lokaler Spezialist für Ausflüge in Hurghada und Tagestouren in ganz Ägypten. Schnorcheln Sie an den Korallenriffen des Roten Meeres, fahren Sie mit dem Quad durch die Wüste, beobachten Sie Delfine in freier Natur — oder besuchen Sie auf einem Tagesausflug ab Hurghada die Pyramiden von Gizeh, Kairo oder die Tempel von Luxor. Jedes Erlebnis wird von unserem eigenen Team geprüft, inklusive Hotelabholung und sofortiger Bestätigung.",
                                "not just tours — ваш местный специалист по экскурсиям в Хургаде и однодневным турам по всему Египту. Поплавайте с маской у коралловых рифов Красного моря, прокатитесь на квадроцикле по пустыне, понаблюдайте за дельфинами в дикой природе — или отправляйтесь из Хургады на однодневную экскурсию к пирамидам Гизы, в Каир или к храмам Луксора. Каждое впечатление проверено нашей командой, с трансфером из отеля и мгновенным подтверждением.",
                                "not just tours è il tuo specialista locale per escursioni a Hurghada e gite di un giorno in tutto l'Egitto. Fai snorkeling sulle barriere coralline del Mar Rosso, attraversa il deserto in quad, osserva i delfini in libertà — oppure parti da Hurghada per una gita di un giorno alle Piramidi di Giza, al Cairo o ai templi di Luxor. Ogni esperienza è verificata dal nostro team, con prelievo in hotel e conferma immediata.",
                                "not just tours is jouw lokale specialist voor excursies in Hurghada en dagtochten door heel Egypte. Snorkel bij de koraalriffen van de Rode Zee, steek de woestijn over per quad, spot dolfijnen in het wild — of ga vanuit Hurghada op dagtocht naar de piramides van Gizeh, Caïro of de tempels van Luxor. Elke ervaring is gecontroleerd door ons eigen team, met hotelophaal en directe bevestiging.",
                                "not just tours to Twój lokalny specjalista od wycieczek w Hurghadzie i jednodniowych wycieczek po całym Egipcie. Nurkuj z rurką przy rafach koralowych Morza Czerwonego, przemierz pustynię quadem, obserwuj delfiny na wolności — albo wybierz się z Hurghady na jednodniową wycieczkę do piramid w Gizie, Kairu lub świątyń Luksoru. Każde doświadczenie sprawdza nasz własny zespół, z odbiorem z hotelu i natychmiastowym potwierdzeniem.",
                                "not just tours — ваш місцевий спеціаліст з екскурсій у Хургаді та одноденних турів по всьому Єгипту. Пірнайте з маскою біля коралових рифів Червоного моря, перетніть пустелю на квадроциклі, поспостерігайте за дельфінами в дикій природі — або вирушайте з Хургади на одноденну екскурсію до пірамід Гізи, Каїра чи храмів Луксора. Кожне враження перевірене нашою командою, з трансфером із готелю та миттєвим підтвердженням.",
                                "not just tours es tu especialista local en excursiones en Hurgada y viajes de un día por todo Egipto. Haz esnórquel en los arrecifes de coral del mar Rojo, cruza el desierto en quad, observa delfines en libertad — o únete a una excursión de un día desde Hurgada a las pirámides de Guiza, El Cairo o los templos de Lúxor. Cada experiencia está verificada por nuestro propio equipo, con recogida en el hotel y confirmación inmediata.",
                                "not just tours je váš místní specialista na výlety v Hurghadě a jednodenní výlety po celém Egyptě. Šnorchlujte u korálových útesů Rudého moře, projeďte poušť na čtyřkolce, pozorujte delfíny ve volné přírodě — nebo vyrazte z Hurghady na jednodenní výlet k pyramidám v Gíze, do Káhiry či k chrámům v Luxoru. Každý zážitek prověřuje náš vlastní tým, s vyzvednutím v hotelu a okamžitým potvrzením.",
                                "not just tours este specialistul tău local pentru excursii în Hurghada și excursii de o zi în tot Egiptul. Fă snorkeling la recifele de corali ale Mării Roșii, traversează deșertul cu ATV-ul, observă delfinii în libertate — sau pleacă din Hurghada într-o excursie de o zi la piramidele din Giza, la Cairo sau la templele din Luxor. Fiecare experiență este verificată de echipa noastră, cu preluare de la hotel și confirmare instantanee.",
                                "A not just tours az Ön helyi szakértője a hurghadai kirándulásokhoz és az egyiptomi egynapos túrákhoz. Sznorkelezzen a Vörös-tenger korallzátonyainál, szelje át a sivatagot quaddal, figyelje meg a delfineket a szabadban — vagy induljon Hurghadából egynapos túrára a gízai piramisokhoz, Kairóba vagy Luxor templomaihoz. Minden élményt a saját csapatunk ellenőriz, szállodai transzferrel és azonnali visszaigazolással.",
                                "not just tours est votre spécialiste local des excursions à Hurghada et des excursions d'une journée à travers l'Égypte. Faites du snorkeling sur les récifs coralliens de la mer Rouge, traversez le désert en quad, observez les dauphins en liberté — ou partez d'Hurghada pour une excursion d'une journée vers les pyramides de Gizeh, Le Caire ou les temples de Louxor. Chaque expérience est vérifiée par notre propre équipe, avec prise en charge à l'hôtel et confirmation instantanée."),
                        Translations.of(
                                "Book online in minutes, with support in your language before and during your trip. Our airport transfers cover the whole Red Sea coast — Hurghada, El Gouna, Makadi Bay, Sahl Hasheesh and Soma Bay — so your holiday is taken care of from landing to departure.",
                                "Buchen Sie online in wenigen Minuten — mit Betreuung in Ihrer Sprache, vor und während Ihrer Reise. Unsere Flughafentransfers decken die gesamte Rotmeerküste ab — Hurghada, El Gouna, Makadi Bay, Sahl Hasheesh und Soma Bay — damit Ihr Urlaub von der Landung bis zum Abflug in guten Händen ist.",
                                "Бронируйте онлайн за несколько минут — с поддержкой на вашем языке до и во время поездки. Наши трансферы из аэропорта охватывают всё побережье Красного моря — Хургаду, Эль-Гуну, Макади-Бей, Сахл-Хашиш и Сома-Бей, — чтобы ваш отпуск был в надёжных руках от посадки до вылета.",
                                "Prenota online in pochi minuti, con assistenza nella tua lingua prima e durante il viaggio. I nostri transfer aeroportuali coprono tutta la costa del Mar Rosso — Hurghada, El Gouna, Makadi Bay, Sahl Hasheesh e Soma Bay — così la tua vacanza è in buone mani dall'atterraggio alla partenza.",
                                "Boek online in enkele minuten, met ondersteuning in jouw taal vóór en tijdens je reis. Onze luchthaventransfers bestrijken de hele kust van de Rode Zee — Hurghada, El Gouna, Makadi Bay, Sahl Hasheesh en Soma Bay — zodat je vakantie geregeld is van landing tot vertrek.",
                                "Rezerwuj online w kilka minut, ze wsparciem w Twoim języku przed podróżą i w jej trakcie. Nasze transfery lotniskowe obejmują całe wybrzeże Morza Czerwonego — Hurghadę, El Gouna, Makadi Bay, Sahl Hasheesh i Soma Bay — dzięki czemu Twój urlop jest zaopiekowany od lądowania po wylot.",
                                "Бронюйте онлайн за кілька хвилин — із підтримкою вашою мовою до та під час подорожі. Наші трансфери з аеропорту охоплюють усе узбережжя Червоного моря — Хургаду, Ель-Гуну, Макаді-Бей, Сахл-Хашиш і Сома-Бей, — тож ваша відпустка в надійних руках від посадки до вильоту.",
                                "Reserva en línea en minutos, con asistencia en tu idioma antes y durante el viaje. Nuestros traslados desde el aeropuerto cubren toda la costa del mar Rojo — Hurgada, El Gouna, Makadi Bay, Sahl Hasheesh y Soma Bay — para que tus vacaciones estén resueltas del aterrizaje a la salida.",
                                "Rezervujte online během pár minut, s podporou ve vašem jazyce před cestou i během ní. Naše letištní transfery pokrývají celé pobřeží Rudého moře — Hurghadu, El Gounu, Makadi Bay, Sahl Hasheesh i Soma Bay — takže je o vaši dovolenou postaráno od přistání až po odlet.",
                                "Rezervă online în câteva minute, cu asistență în limba ta înainte și în timpul călătoriei. Transferurile noastre de la aeroport acoperă întreaga coastă a Mării Roșii — Hurghada, El Gouna, Makadi Bay, Sahl Hasheesh și Soma Bay — astfel încât vacanța ta este pe mâini bune de la aterizare până la plecare.",
                                "Foglaljon online percek alatt, utazás előtt és közben is az Ön nyelvén elérhető ügyfélszolgálattal. Reptéri transzfereink a teljes vörös-tengeri partot lefedik — Hurghada, El Gouna, Makadi Bay, Sahl Hasheesh és Soma Bay —, így nyaralása a leszállástól az indulásig jó kezekben van.",
                                "Réservez en ligne en quelques minutes, avec une assistance dans votre langue avant et pendant votre voyage. Nos transferts aéroport couvrent toute la côte de la mer Rouge — Hurghada, El Gouna, Makadi Bay, Sahl Hasheesh et Soma Bay — pour des vacances prises en charge de l'atterrissage au départ.")));
    }
}
