package com.example.demo.content.internal.domain.faq;

import com.example.demo.content.internal.domain.pages.Translations;
import java.util.List;
import java.util.UUID;

/**
 * The built-in FAQs the database is seeded with on startup (see {@code FaqSeeder}) — the storefront's existing
 * questions, translated into every language. Their ids are <strong>stable</strong> so re-seeding is idempotent and a
 * page's FAQ section can reference them by id. {@link #homepageQuestionIds()} is the default selection the home page
 * shows.
 */
public final class FaqDefaults {

    public static final UUID PAY_UPFRONT = UUID.fromString("faa00000-0000-4000-8000-000000000001");
    public static final UUID CANCELLATION = UUID.fromString("faa00000-0000-4000-8000-000000000002");
    public static final UUID TRANSFERS = UUID.fromString("faa00000-0000-4000-8000-000000000003");
    public static final UUID GUIDES = UUID.fromString("faa00000-0000-4000-8000-000000000004");
    public static final UUID PAY_SAFE = UUID.fromString("faa00000-0000-4000-8000-000000000005");
    public static final UUID HELP = UUID.fromString("faa00000-0000-4000-8000-000000000006");

    private FaqDefaults() {
    }

    /** Every built-in FAQ, in display order. */
    public static List<Faq> all() {
        return List.of(
                Faq.of(PAY_UPFRONT, FaqCategory.PAYMENT,
                        Translations.of("Do I need to pay the full amount upfront?",
                                "Muss ich den gesamten Betrag im Voraus bezahlen?",
                                "Нужно ли платить всю сумму сразу?",
                                "Devo pagare l'intero importo in anticipo?",
                                "Moet ik het volledige bedrag vooraf betalen?",
                                "Czy muszę zapłacić całą kwotę z góry?",
                                "Чи потрібно платити всю суму одразу?",
                                "¿Tengo que pagar el importe completo por adelantado?",
                                "Musím zaplatit celou částku předem?",
                                "Trebuie să plătesc suma întreagă în avans?",
                                "A teljes összeget előre kell kifizetnem?",
                                "Dois-je payer la totalité à l'avance ?"),
                        Translations.of(
                                "You can secure most experiences with a small deposit and pay the rest later — details are shown at checkout.",
                                "Die meisten Erlebnisse können Sie mit einer kleinen Anzahlung sichern und den Rest später zahlen – die Details sehen Sie an der Kasse.",
                                "Большинство впечатлений можно забронировать с небольшим депозитом и оплатить остаток позже — детали показаны при оформлении.",
                                "Puoi assicurarti la maggior parte delle esperienze con un piccolo acconto e pagare il resto più tardi — i dettagli sono mostrati al checkout.",
                                "De meeste ervaringen kun je vastleggen met een kleine aanbetaling en de rest later betalen — de details zie je bij het afrekenen.",
                                "Większość atrakcji możesz zarezerwować z niewielkim zadatkiem i dopłacić resztę później — szczegóły zobaczysz przy realizacji zamówienia.",
                                "Більшість вражень можна забронювати з невеликим завдатком і сплатити решту пізніше — деталі показані під час оформлення.",
                                "Puedes reservar la mayoría de experiencias con un pequeño depósito y pagar el resto más tarde: los detalles se muestran al finalizar la compra.",
                                "Většinu zážitků si můžete zajistit malou zálohou a zbytek doplatit později — podrobnosti uvidíte u pokladny.",
                                "Poți rezerva majoritatea experiențelor cu un mic avans și plăti restul mai târziu — detaliile apar la finalizarea comenzii.",
                                "A legtöbb élményt egy kis előleggel lefoglalhatod, a többit később fizeted — a részleteket a fizetésnél látod.",
                                "Vous pouvez réserver la plupart des expériences avec un petit acompte et payer le reste plus tard — les détails s'affichent au paiement."),
                        1),
                Faq.of(CANCELLATION, FaqCategory.CANCELLATION,
                        Translations.of("Can I cancel my booking?",
                                "Kann ich meine Buchung stornieren?",
                                "Могу ли я отменить бронирование?",
                                "Posso cancellare la mia prenotazione?",
                                "Kan ik mijn boeking annuleren?",
                                "Czy mogę anulować rezerwację?",
                                "Чи можу я скасувати бронювання?",
                                "¿Puedo cancelar mi reserva?",
                                "Mohu zrušit svou rezervaci?",
                                "Pot anula rezervarea?",
                                "Lemondhatom a foglalásom?",
                                "Puis-je annuler ma réservation ?"),
                        Translations.of(
                                "Most excursions offer free cancellation up to 24 hours before the start time. Look for the free-cancellation badge.",
                                "Die meisten Ausflüge bieten kostenlose Stornierung bis 24 Stunden vor Beginn. Achten Sie auf das Kostenlos-Stornieren-Abzeichen.",
                                "Большинство экскурсий можно бесплатно отменить за 24 часа до начала. Ищите значок бесплатной отмены.",
                                "La maggior parte delle escursioni offre la cancellazione gratuita fino a 24 ore prima dell'inizio. Cerca il badge di cancellazione gratuita.",
                                "De meeste excursies bieden gratis annulering tot 24 uur voor aanvang. Let op het gratis-annuleren-label.",
                                "Większość wycieczek oferuje bezpłatne anulowanie do 24 godzin przed rozpoczęciem. Szukaj plakietki bezpłatnego anulowania.",
                                "Більшість екскурсій можна безкоштовно скасувати за 24 години до початку. Шукайте позначку безкоштовного скасування.",
                                "La mayoría de las excursiones ofrecen cancelación gratuita hasta 24 horas antes del inicio. Busca la insignia de cancelación gratuita.",
                                "Většina výletů nabízí bezplatné zrušení až 24 hodin před začátkem. Hledejte odznak bezplatného zrušení.",
                                "Majoritatea excursiilor oferă anulare gratuită cu până la 24 de ore înainte de start. Caută eticheta de anulare gratuită.",
                                "A legtöbb kirándulás ingyenes lemondást kínál a kezdés előtt 24 óráig. Keresd az ingyenes lemondás jelvényt.",
                                "La plupart des excursions offrent l'annulation gratuite jusqu'à 24 heures avant le départ. Repérez le badge d'annulation gratuite."),
                        2),
                Faq.of(TRANSFERS, FaqCategory.TRANSFERS,
                        Translations.of("How do airport transfers work?",
                                "Wie funktionieren Flughafentransfers?",
                                "Как работают трансферы из аэропорта?",
                                "Come funzionano i transfer aeroportuali?",
                                "Hoe werken luchthaventransfers?",
                                "Jak działają transfery lotniskowe?",
                                "Як працюють трансфери з аеропорту?",
                                "¿Cómo funcionan los traslados al aeropuerto?",
                                "Jak fungují letištní transfery?",
                                "Cum funcționează transferurile de la aeroport?",
                                "Hogyan működnek a reptéri transzferek?",
                                "Comment fonctionnent les transferts aéroport ?"),
                        Translations.of(
                                "Your driver tracks your flight and waits at arrivals with a name sign. Pickup details are on your voucher.",
                                "Ihr Fahrer verfolgt Ihren Flug und wartet an der Ankunft mit einem Namensschild. Die Abholdetails stehen auf Ihrem Voucher.",
                                "Водитель отслеживает ваш рейс и встречает в зоне прилёта с табличкой. Детали встречи указаны в ваучере.",
                                "Il tuo autista monitora il volo e ti aspetta agli arrivi con un cartello col nome. I dettagli del ritrovo sono sul voucher.",
                                "Je chauffeur volgt je vlucht en wacht bij aankomst met een naambordje. De ophaaldetails staan op je voucher.",
                                "Kierowca śledzi Twój lot i czeka w hali przylotów z tabliczką z imieniem. Szczegóły odbioru są na voucherze.",
                                "Водій відстежує ваш рейс і зустрічає в зоні прильоту з табличкою. Деталі зустрічі — у ваучері.",
                                "Tu conductor sigue tu vuelo y te espera en llegadas con un cartel con tu nombre. Los detalles de recogida están en tu bono.",
                                "Řidič sleduje váš let a čeká v příletové hale s cedulkou se jménem. Podrobnosti o vyzvednutí jsou na voucheru.",
                                "Șoferul îți urmărește zborul și te așteaptă la sosiri cu o pancartă cu numele. Detaliile de preluare sunt pe voucher.",
                                "A sofőröd követi a járatod, és a névtáblával vár az érkezéseknél. A felvétel részletei a voucheren vannak.",
                                "Votre chauffeur suit votre vol et vous attend aux arrivées avec une pancarte à votre nom. Les détails de prise en charge figurent sur votre bon."),
                        3),
                Faq.of(GUIDES, FaqCategory.EXCURSIONS,
                        Translations.of("Are the guides English speaking?",
                                "Sprechen die Guides Englisch?",
                                "Говорят ли гиды по-английски?",
                                "Le guide parlano inglese?",
                                "Spreken de gidsen Engels?",
                                "Czy przewodnicy mówią po angielsku?",
                                "Чи розмовляють гіди англійською?",
                                "¿Los guías hablan inglés?",
                                "Mluví průvodci anglicky?",
                                "Ghizii vorbesc engleză?",
                                "Beszélnek a túravezetők angolul?",
                                "Les guides parlent-ils anglais ?"),
                        Translations.of("Yes — all our partner guides speak English, and many speak additional languages too.",
                                "Ja – alle unsere Partner-Guides sprechen Englisch, und viele sprechen auch weitere Sprachen.",
                                "Да — все наши гиды-партнёры говорят по-английски, а многие владеют и другими языками.",
                                "Sì — tutte le nostre guide partner parlano inglese e molte parlano anche altre lingue.",
                                "Ja — al onze partnergidsen spreken Engels, en velen spreken ook andere talen.",
                                "Tak — wszyscy nasi przewodnicy partnerscy mówią po angielsku, a wielu zna też inne języki.",
                                "Так — усі наші гіди-партнери розмовляють англійською, а багато хто володіє й іншими мовами.",
                                "Sí — todos nuestros guías asociados hablan inglés, y muchos hablan también otros idiomas.",
                                "Ano — všichni naši partnerští průvodci mluví anglicky a mnozí ovládají i další jazyky.",
                                "Da — toți ghizii noștri parteneri vorbesc engleză, iar mulți vorbesc și alte limbi.",
                                "Igen — minden partnervezetőnk beszél angolul, és sokan további nyelveken is.",
                                "Oui — tous nos guides partenaires parlent anglais, et beaucoup parlent aussi d'autres langues."),
                        4),
                Faq.of(PAY_SAFE, FaqCategory.PAYMENT,
                        Translations.of("Is it safe to pay online?",
                                "Ist die Online-Zahlung sicher?",
                                "Безопасно ли платить онлайн?",
                                "È sicuro pagare online?",
                                "Is online betalen veilig?",
                                "Czy płacenie online jest bezpieczne?",
                                "Чи безпечно платити онлайн?",
                                "¿Es seguro pagar en línea?",
                                "Je bezpečné platit online?",
                                "Este sigur să plătesc online?",
                                "Biztonságos az online fizetés?",
                                "Le paiement en ligne est-il sécurisé ?"),
                        Translations.of("Payments are processed securely. We never store your card details on our servers.",
                                "Zahlungen werden sicher verarbeitet. Ihre Kartendaten speichern wir niemals auf unseren Servern.",
                                "Платежи обрабатываются безопасно. Мы никогда не храним данные вашей карты на наших серверах.",
                                "I pagamenti sono elaborati in modo sicuro. Non memorizziamo mai i dati della tua carta sui nostri server.",
                                "Betalingen worden veilig verwerkt. We slaan je kaartgegevens nooit op onze servers op.",
                                "Płatności są przetwarzane bezpiecznie. Nigdy nie przechowujemy danych Twojej karty na naszych serwerach.",
                                "Платежі обробляються безпечно. Ми ніколи не зберігаємо дані вашої картки на наших серверах.",
                                "Los pagos se procesan de forma segura. Nunca almacenamos los datos de tu tarjeta en nuestros servidores.",
                                "Platby jsou zpracovávány bezpečně. Údaje o vaší kartě nikdy neukládáme na našich serverech.",
                                "Plățile sunt procesate în siguranță. Nu stocăm niciodată datele cardului tău pe serverele noastre.",
                                "A fizetéseket biztonságosan dolgozzuk fel. A kártyaadataidat soha nem tároljuk a szervereinken.",
                                "Les paiements sont traités en toute sécurité. Nous ne stockons jamais les données de votre carte sur nos serveurs."),
                        5),
                Faq.of(HELP, FaqCategory.SUPPORT,
                        Translations.of("What if I need help during my trip?",
                                "Was, wenn ich während meiner Reise Hilfe brauche?",
                                "Что делать, если мне нужна помощь во время поездки?",
                                "E se avessi bisogno di aiuto durante il viaggio?",
                                "Wat als ik hulp nodig heb tijdens mijn reis?",
                                "Co, jeśli będę potrzebować pomocy podczas podróży?",
                                "Що робити, якщо мені потрібна допомога під час подорожі?",
                                "¿Y si necesito ayuda durante mi viaje?",
                                "Co když budu během cesty potřebovat pomoc?",
                                "Ce fac dacă am nevoie de ajutor în timpul călătoriei?",
                                "Mi van, ha segítségre van szükségem az utazás alatt?",
                                "Et si j'ai besoin d'aide pendant mon voyage ?"),
                        Translations.of("Our support team is available 24/7 via WhatsApp and chat to help with anything.",
                                "Unser Support-Team ist rund um die Uhr über WhatsApp und Chat für Sie da.",
                                "Наша служба поддержки доступна круглосуточно в WhatsApp и чате, чтобы помочь с чем угодно.",
                                "Il nostro team di assistenza è disponibile 24/7 su WhatsApp e in chat per aiutarti con qualsiasi cosa.",
                                "Ons supportteam is 24/7 bereikbaar via WhatsApp en chat om je overal mee te helpen.",
                                "Nasz zespół wsparcia jest dostępny 24/7 przez WhatsApp i czat, aby pomóc we wszystkim.",
                                "Наша команда підтримки доступна цілодобово у WhatsApp і чаті, щоб допомогти з будь-чим.",
                                "Nuestro equipo de soporte está disponible 24/7 por WhatsApp y chat para ayudarte con cualquier cosa.",
                                "Náš tým podpory je k dispozici 24/7 přes WhatsApp a chat, aby vám s čímkoli pomohl.",
                                "Echipa noastră de asistență este disponibilă 24/7 pe WhatsApp și chat pentru a te ajuta cu orice.",
                                "Ügyfélszolgálatunk a nap 24 órájában elérhető WhatsApp-on és chaten, hogy bármiben segítsen.",
                                "Notre équipe d'assistance est disponible 24h/24 et 7j/7 sur WhatsApp et par chat pour vous aider."),
                        6));
    }

    /** The FAQ ids the home page's FAQ section shows by default (all six built-ins, in order). */
    public static List<UUID> homepageQuestionIds() {
        return List.of(PAY_UPFRONT, CANCELLATION, TRANSFERS, GUIDES, PAY_SAFE, HELP);
    }
}
