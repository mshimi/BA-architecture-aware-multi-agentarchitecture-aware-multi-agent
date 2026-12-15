package com.example.demo.content.internal.domain.pages.aboutpage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The About page <strong>journey / timeline</strong> — {@code eyebrow} / {@code heading} / {@code subheading}, an
 * {@code assurance} callout, and an ordered list of {@link Milestone}s (each a language-neutral {@code year} + a
 * frontend {@code icon} key + translatable {@code title} / {@code body}). Stable {@link #key()} is
 * {@code "aboutJourney"}; {@link #defaults()} ships the copy in every language.
 */
public record AboutJourney(String key, boolean visible, Translated<String> eyebrow, Translated<String> heading,
        Translated<String> subheading, Translated<String> assurance, List<Milestone> milestones) implements Section {

    /** The stable section key for the about journey. */
    public static final String KEY = "aboutJourney";

    /** One milestone — {@code year} is language-neutral; {@code icon} is a frontend key; copy is translatable. */
    public record Milestone(boolean visible, String year, String icon, Translated<String> title,
            Translated<String> body) {
    }

    /** The built-in default about journey — shown, four milestones, copy in every language. */
    /**
     * Ships <strong>hidden</strong>. The milestones below are dated 2016, 2018, 2021 and 2024 for a company that
     * began trading in 2026 — a history that has not happened yet, told as though it had. "From one boat to a
     * whole community" cannot be softened into truth either: nothing grew, because nothing has had time to.
     *
     * <p>Kept rather than deleted because a first genuine milestone is a year away and the timeline layout is
     * already built. The first real entry is the launch itself.
     */
    public static AboutJourney defaults() {
        return new AboutJourney(
                KEY,
                false,
                Translations.of("Our journey", "Unser Weg", "Наш путь", "Il nostro percorso", "Onze reis",
                        "Nasza droga", "Наш шлях", "Nuestro camino", "Naše cesta", "Parcursul nostru", "Az utunk",
                        "Notre parcours"),
                Translations.of("From one boat to a whole community", "Von einem Boot zu einer ganzen Gemeinschaft",
                        "От одной лодки до целого сообщества", "Da una barca a un'intera comunità",
                        "Van één boot tot een hele gemeenschap", "Od jednej łodzi do całej społeczności",
                        "Від одного човна до цілої спільноти", "De un solo barco a toda una comunidad",
                        "Od jedné lodi k celé komunitě", "De la o barcă la o întreagă comunitate",
                        "Egyetlen hajótól egy egész közösségig", "D'un seul bateau à toute une communauté"),
                Translations.of(
                        "Eight years of learning what travellers really want — and building the team to deliver it, one trip at a time.",
                        "Acht Jahre, in denen wir gelernt haben, was Reisende wirklich wollen – und das Team aufgebaut haben, um es zu liefern, eine Reise nach der anderen.",
                        "Восемь лет, за которые мы поняли, чего действительно хотят путешественники, и собрали команду, чтобы это давать — поездка за поездкой.",
                        "Otto anni per capire cosa vogliono davvero i viaggiatori — e costruire il team per offrirlo, un viaggio alla volta.",
                        "Acht jaar leren wat reizigers echt willen — en het team bouwen om dat te leveren, reis voor reis.",
                        "Osiem lat poznawania, czego naprawdę chcą podróżni — i budowania zespołu, by to dostarczać, podróż po podróży.",
                        "Вісім років, за які ми зрозуміли, чого справді хочуть мандрівники, і зібрали команду, щоб це давати — подорож за подорожжю.",
                        "Ocho años aprendiendo lo que de verdad quieren los viajeros, y formando el equipo para ofrecerlo, viaje a viaje.",
                        "Osm let poznávání, co cestovatelé skutečně chtějí — a budování týmu, který to doručí, jeden výlet po druhém.",
                        "Opt ani în care am învățat ce își doresc cu adevărat călătorii — și am construit echipa care să le ofere, o călătorie pe rând.",
                        "Nyolc év, amíg megtanultuk, mit szeretnének valójában az utazók — és felépítettük a csapatot, amely ezt nyújtja, utazásról utazásra.",
                        "Huit années à apprendre ce que veulent vraiment les voyageurs — et à bâtir l'équipe pour le leur offrir, un voyage à la fois."),
                Translations.of("Still independent, still local, still guide-owned.",
                        "Immer noch unabhängig, immer noch lokal, immer noch in Guide-Hand.",
                        "По-прежнему независимы, по-прежнему местные, по-прежнему принадлежим гидам.",
                        "Ancora indipendenti, ancora local, ancora di proprietà delle guide.",
                        "Nog steeds onafhankelijk, nog steeds lokaal, nog steeds in handen van gidsen.",
                        "Wciąż niezależni, wciąż lokalni, wciąż należący do przewodników.",
                        "Досі незалежні, досі місцеві, досі належимо гідам.",
                        "Seguimos independientes, seguimos locales, seguimos siendo propiedad de guías.",
                        "Stále nezávislí, stále místní, stále v rukou průvodců.",
                        "Tot independenți, tot locali, tot deținuți de ghizi.",
                        "Még mindig függetlenek, még mindig helyiek, még mindig idegenvezetők tulajdonában.",
                        "Toujours indépendants, toujours locaux, toujours détenus par des guides."),
                List.of(
                        milestone("2016", "anchor",
                                Translations.of("Two guides, one boat", "Zwei Guides, ein Boot", "Два гида, одна лодка",
                                        "Due guide, una barca", "Twee gidsen, één boot", "Dwóch przewodników, jedna łódź",
                                        "Два гіди, один човен", "Dos guías, un barco", "Dva průvodci, jedna loď",
                                        "Doi ghizi, o barcă", "Két idegenvezető, egy hajó", "Deux guides, un bateau"),
                                Translations.of(
                                        "It started with a couple of divers in Hurghada answering the same question: “what should we do today?”",
                                        "Es begann mit ein paar Tauchern in Hurghada, die immer wieder dieselbe Frage beantworteten: „Was sollen wir heute machen?“",
                                        "Всё началось с пары дайверов в Хургаде, которые снова и снова отвечали на один и тот же вопрос: «чем сегодня заняться?»",
                                        "È iniziato con un paio di sub a Hurghada che rispondevano sempre alla stessa domanda: “cosa facciamo oggi?”",
                                        "Het begon met een paar duikers in Hurghada die steeds dezelfde vraag beantwoordden: “wat zullen we vandaag doen?”",
                                        "Zaczęło się od kilku nurków w Hurghadzie, którzy wciąż odpowiadali na to samo pytanie: „co dziś robimy?”",
                                        "Усе почалося з кількох дайверів у Хургаді, які знову й знову відповідали на те саме запитання: «чим сьогодні зайнятися?»",
                                        "Empezó con un par de buceadores en Hurghada respondiendo a la misma pregunta: “¿qué hacemos hoy?”",
                                        "Začalo to s pár potápěči v Hurghadě, kteří odpovídali na stále stejnou otázku: „co dnes budeme dělat?“",
                                        "A început cu câțiva scafandri din Hurghada care răspundeau la aceeași întrebare: „ce facem azi?”",
                                        "Néhány hurghadai búvárral kezdődött, akik ugyanazt a kérdést válaszolgatták: „mit csináljunk ma?”",
                                        "Tout a commencé avec quelques plongeurs à Hurghada qui répondaient à la même question : « qu'est-ce qu'on fait aujourd'hui ? »")),
                        milestone("2018", "compass",
                                Translations.of("The platform is born", "Die Plattform entsteht",
                                        "Рождается платформа", "Nasce la piattaforma", "Het platform is geboren",
                                        "Powstaje platforma", "Народжується платформа", "Nace la plataforma",
                                        "Rodí se platforma", "Se naște platforma", "Megszületik a platform",
                                        "La plateforme voit le jour"),
                                Translations.of(
                                        "We put our handpicked trips online so travellers could book with confidence instead of guesswork.",
                                        "Wir stellten unsere handverlesenen Touren online, damit Reisende sicher buchen konnten, statt zu raten.",
                                        "Мы разместили наши тщательно отобранные туры онлайн, чтобы путешественники бронировали уверенно, а не наугад.",
                                        "Abbiamo messo online i nostri viaggi selezionati così i viaggiatori potevano prenotare con fiducia invece che a caso.",
                                        "We zetten onze zorgvuldig gekozen trips online zodat reizigers met vertrouwen konden boeken in plaats van gokken.",
                                        "Umieściliśmy nasze starannie wybrane wycieczki online, aby podróżni rezerwowali z pewnością, a nie na oślep.",
                                        "Ми розмістили наші ретельно відібрані тури онлайн, щоб мандрівники бронювали впевнено, а не навмання.",
                                        "Pusimos nuestros viajes seleccionados en línea para que los viajeros reservaran con confianza en vez de a ciegas.",
                                        "Naše pečlivě vybrané výlety jsme dali online, aby cestovatelé rezervovali s jistotou, ne odhadem.",
                                        "Am pus online excursiile noastre atent alese, ca turiștii să rezerve cu încredere, nu la ghici.",
                                        "Gondosan válogatott túráinkat online tettük, hogy az utazók magabiztosan foglaljanak, ne találgassanak.",
                                        "Nous avons mis nos excursions triées sur le volet en ligne pour que les voyageurs réservent en confiance plutôt qu'au hasard.")),
                        milestone("2021", "sparkles",
                                Translations.of("Beyond the water", "Über das Wasser hinaus", "За пределами воды",
                                        "Oltre l'acqua", "Verder dan het water", "Poza wodą", "За межами води",
                                        "Más allá del agua", "Za hranice vody", "Dincolo de apă", "A vízen túl",
                                        "Au-delà de l'eau"),
                                Translations.of(
                                        "Desert safaris, city tours and Nile cruises joined the lineup — all held to the same standard.",
                                        "Wüstensafaris, Städtetouren und Nilkreuzfahrten kamen dazu – alle nach demselben Standard.",
                                        "К программе добавились сафари по пустыне, экскурсии по городам и круизы по Нилу — все того же уровня.",
                                        "Safari nel deserto, tour delle città e crociere sul Nilo si sono aggiunti — tutti allo stesso standard.",
                                        "Woestijnsafari's, stadstours en Nijlcruises kwamen erbij — allemaal met dezelfde standaard.",
                                        "Do oferty dołączyły safari na pustyni, wycieczki po miastach i rejsy po Nilu — wszystkie na tym samym poziomie.",
                                        "До програми додалися сафарі пустелею, екскурсії містами та круїзи Нілом — усі того самого рівня.",
                                        "Se sumaron safaris por el desierto, tours por la ciudad y cruceros por el Nilo, todos con el mismo estándar.",
                                        "Přibyla pouštní safari, prohlídky měst a plavby po Nilu — vše ve stejném standardu.",
                                        "Li s-au alăturat safari în deșert, tururi ale orașelor și croaziere pe Nil — toate la același standard.",
                                        "Sivatagi szafarik, városnézések és nílusi hajóutak csatlakoztak — mind ugyanazon a színvonalon.",
                                        "Safaris dans le désert, visites de villes et croisières sur le Nil ont rejoint l'offre — tous au même standard.")),
                        milestone("2024", "rocket",
                                Translations.of("A whole community", "Eine ganze Gemeinschaft", "Целое сообщество",
                                        "Un'intera comunità", "Een hele gemeenschap", "Cała społeczność",
                                        "Ціла спільнота", "Toda una comunidad", "Celá komunita", "O întreagă comunitate",
                                        "Egy egész közösség", "Toute une communauté"),
                                Translations.of(
                                        "Dozens of local guides and thousands of five-star trips later, still independent and still local.",
                                        "Dutzende lokale Guides und Tausende Fünf-Sterne-Reisen später – immer noch unabhängig und immer noch lokal.",
                                        "Десятки местных гидов и тысячи пятизвёздочных поездок спустя — по-прежнему независимы и по-прежнему местные.",
                                        "Decine di guide locali e migliaia di viaggi a cinque stelle dopo, ancora indipendenti e ancora local.",
                                        "Tientallen lokale gidsen en duizenden vijfsterrenreizen later — nog steeds onafhankelijk en nog steeds lokaal.",
                                        "Dziesiątki lokalnych przewodników i tysiące pięciogwiazdkowych podróży później — wciąż niezależni i wciąż lokalni.",
                                        "Десятки місцевих гідів і тисячі п'ятизіркових подорожей потому — досі незалежні й досі місцеві.",
                                        "Docenas de guías locales y miles de viajes de cinco estrellas después, seguimos independientes y locales.",
                                        "O desítky místních průvodců a tisíce pětihvězdičkových výletů později — stále nezávislí a stále místní.",
                                        "Zeci de ghizi locali și mii de călătorii de cinci stele mai târziu, tot independenți și tot locali.",
                                        "Több tucat helyi idegenvezető és több ezer ötcsillagos utazás után — még mindig függetlenül és helyiként.",
                                        "Des dizaines de guides locaux et des milliers de voyages cinq étoiles plus tard, toujours indépendants et locaux."))));
    }

    private static Milestone milestone(String year, String icon, Translated<String> title, Translated<String> body) {
        return new Milestone(true, year, icon, title, body);
    }
}
