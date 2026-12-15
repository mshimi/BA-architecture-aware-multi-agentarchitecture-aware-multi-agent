package com.example.demo.content.internal.domain.pages.cookiespage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The table of cookies this application actually sets — the part of a cookie policy a supervisory authority reads
 * first, and the reason it is a structured section rather than prose: a row must be added whenever a cookie is added,
 * and a table an admin can edit row-by-row makes that possible without a deploy.
 *
 * <p>A row's {@code name} is the literal cookie name and stays language-neutral; its purpose and lifetime are
 * translatable, because "1 year" and "Session" are read, not parsed. Stable {@link #key()} is {@code "cookieTable"}.
 *
 * <p>{@code afterAnchor} names the {@link com.example.demo.content.internal.domain.pages.Clause clause} the table is
 * rendered beneath — the table belongs to the argument of a specific clause ("these are the ones we cannot do
 * without") rather than standing alone, and a section list is flat. Blank puts it after the last clause.
 */
public record CookieTable(String key, boolean visible, Translated<String> heading, Translated<String> cookieColumn,
        Translated<String> purposeColumn, Translated<String> lifetimeColumn, String afterAnchor, List<Row> rows)
        implements Section {

    /** The stable section key for the cookie table. */
    public static final String KEY = "cookieTable";

    public CookieTable {
        rows = rows == null ? List.of() : List.copyOf(rows);
    }

    /** One cookie: its literal {@code name}, what it does, and how long it lasts. */
    public record Row(boolean visible, String name, Translated<String> purpose, Translated<String> lifetime) {
    }

    // The durations, shared by the rows that carry them. A lifetime is read, not parsed, so it is translated like
    // any other sentence — "1 year" means nothing to a visitor who does not read English.
    private static final Translated<String> SESSION = Translations.of("Session", "Sitzung", "Сессия", "Sessione",
            "Sessie", "Sesja", "Сеанс", "Sesión", "Relace", "Sesiune", "Munkamenet", "Session");
    private static final Translated<String> ONE_YEAR = Translations.of("1 year", "1 Jahr", "1 год", "1 anno",
            "1 jaar", "1 rok", "1 рік", "1 año", "1 rok", "1 an", "1 év", "1 an");
    private static final Translated<String> TWO_YEARS = Translations.of("2 years", "2 Jahre", "2 года", "2 anni",
            "2 jaar", "2 lata", "2 роки", "2 años", "2 roky", "2 ani", "2 év", "2 ans");
    private static final Translated<String> THIRTY_DAYS = Translations.of("30 days", "30 Tage", "30 дней",
            "30 giorni", "30 dagen", "30 dni", "30 днів", "30 días", "30 dní", "30 de zile", "30 nap", "30 jours");

    /**
     * The built-in default table — every cookie this codebase sets today: the necessary ones, the record of the
     * visitor's own cookie choice, and the two Google Analytics cookies that are set <em>only</em> once analytics
     * has been accepted.
     *
     * <p>The names are the literal ones on the wire, checked against the code that writes them: {@code access_token}
     * from {@code AuthCookieFactory}, {@code XSRF-TOKEN} from Spring's {@code CookieCsrfTokenRepository}, and the
     * rest from the frontend (its proxy, its providers and its consent banner).
     */
    public static CookieTable defaults() {
        return new CookieTable(
                KEY,
                true,
                Translations.of("The whole list — everything we remember",
                        "Die ganze Liste — alles, was wir uns merken",
                        "Полный список — всё, что мы запоминаем",
                        "L'elenco completo — tutto ciò che ricordiamo",
                        "De volledige lijst — alles wat we onthouden",
                        "Pełna lista — wszystko, co zapamiętujemy",
                        "Повний список — усе, що ми запам'ятовуємо",
                        "La lista completa: todo lo que recordamos",
                        "Úplný seznam — vše, co si pamatujeme",
                        "Lista completă — tot ce reținem",
                        "A teljes lista — minden, amit megjegyzünk",
                        "La liste complète — tout ce que nous retenons"),
                Translations.of("Cookie", "Cookie", "Файл cookie", "Cookie", "Cookie", "Cookie", "Файл cookie",
                        "Cookie", "Cookie", "Cookie", "Süti", "Cookie"),
                Translations.of("What it does", "Wozu es dient", "Что делает", "Cosa fa", "Wat het doet", "Do czego służy",
                        "Що робить", "Qué hace", "Co dělá", "Ce face", "Mit csinál", "À quoi il sert"),
                Translations.of("Lasts", "Dauer", "Срок", "Durata", "Duur", "Czas", "Термін", "Duración", "Trvání",
                        "Durează", "Meddig", "Durée"),
                "essential",
                List.of(
                        row("access_token",
                                Translations.of(
                                        "Keeps you signed in and holds your cart between pages — including before "
                                                + "you have an account, which is why a cart survives a closed browser.",
                                        "Hält Sie angemeldet und bewahrt Ihren Warenkorb — auch schon ohne Konto, "
                                                + "weshalb ein Warenkorb einen Browser-Neustart übersteht.",
                                        "Сохраняет вход в аккаунт и корзину при переходе между страницами — в том "
                                                + "числе до регистрации, поэтому корзина переживает закрытие браузера.",
                                        "Ti mantiene connesso e conserva il carrello tra le pagine — anche prima di "
                                                + "avere un account, per questo il carrello sopravvive alla chiusura del browser.",
                                        "Houdt je ingelogd en bewaart je winkelwagen tussen pagina's — ook zonder "
                                                + "account, daarom overleeft een winkelwagen het sluiten van de browser.",
                                        "Utrzymuje zalogowanie i przechowuje koszyk między stronami — także zanim "
                                                + "założysz konto, dlatego koszyk przetrwa zamknięcie przeglądarki.",
                                        "Тримає вас у системі та зберігає кошик між сторінками — навіть до створення "
                                                + "облікового запису, тому кошик переживає закриття браузера.",
                                        "Mantiene tu sesión iniciada y conserva el carrito entre páginas — incluso "
                                                + "antes de tener cuenta, por eso el carrito sobrevive al cerrar el navegador.",
                                        "Udržuje vás přihlášené a uchovává košík mezi stránkami — i než máte účet, "
                                                + "proto košík přežije zavření prohlížeče.",
                                        "Vă menține autentificat și păstrează coșul între pagini — inclusiv înainte "
                                                + "de a avea un cont, de aceea coșul supraviețuiește închiderii browserului.",
                                        "Bejelentkezve tart és megőrzi a kosarát az oldalak között — még fiók nélkül "
                                                + "is, ezért a kosár túléli a böngésző bezárását.",
                                        "Vous garde connecté et conserve votre panier d'une page à l'autre — même "
                                                + "avant d'avoir un compte, c'est pourquoi un panier survit à la fermeture du navigateur."),
                                Translations.of(
                                        "1 hour signed in (renewed while you browse) · up to 400 days as a guest",
                                        "1 Stunde angemeldet (verlängert sich beim Surfen) · bis zu 400 Tage als Gast",
                                        "1 час в аккаунте (продлевается во время посещения) · до 400 дней для гостя",
                                        "1 ora da connesso (rinnovata mentre navighi) · fino a 400 giorni come ospite",
                                        "1 uur ingelogd (verlengd tijdens het browsen) · tot 400 dagen als gast",
                                        "1 godzina po zalogowaniu (odnawiana podczas przeglądania) · do 400 dni jako gość",
                                        "1 година в системі (подовжується під час перегляду) · до 400 днів як гість",
                                        "1 hora con sesión iniciada (se renueva mientras navegas) · hasta 400 días como invitado",
                                        "1 hodina po přihlášení (obnovuje se při procházení) · až 400 dní jako host",
                                        "1 oră autentificat (se reînnoiește în timp ce navigați) · până la 400 de zile ca oaspete",
                                        "1 óra bejelentkezve (böngészés közben megújul) · vendégként legfeljebb 400 nap",
                                        "1 heure connecté (renouvelée pendant la navigation) · jusqu'à 400 jours en tant qu'invité")),
                        row("XSRF-TOKEN",
                                Translations.of(
                                        "Protects forms and checkout against cross-site request forgery.",
                                        "Schützt Formulare und Kasse vor Cross-Site-Request-Forgery.",
                                        "Защищает формы и оформление заказа от межсайтовой подделки запросов.",
                                        "Protegge moduli e checkout dalla falsificazione di richieste cross-site.",
                                        "Beschermt formulieren en afrekenen tegen cross-site request forgery.",
                                        "Chroni formularze i płatność przed fałszowaniem żądań międzywitrynowych.",
                                        "Захищає форми та оформлення замовлення від міжсайтової підробки запитів.",
                                        "Protege los formularios y el pago contra la falsificación de peticiones entre sitios.",
                                        "Chrání formuláře a pokladnu před cross-site request forgery.",
                                        "Protejează formularele și finalizarea comenzii împotriva falsificării cererilor între site-uri.",
                                        "Védi az űrlapokat és a fizetést a webhelyek közötti kéréshamisítás ellen.",
                                        "Protège les formulaires et le paiement contre la falsification de requête intersites."),
                                SESSION),
                        row("lang",
                                Translations.of(
                                        "Remembers the language you chose, so pages render in it on first paint.",
                                        "Merkt sich Ihre Sprachwahl, damit Seiten sofort in ihr erscheinen.",
                                        "Запоминает выбранный язык, чтобы страницы сразу открывались на нём.",
                                        "Ricorda la lingua scelta, così le pagine si aprono subito in quella lingua.",
                                        "Onthoudt de taal die je koos, zodat pagina's er meteen in verschijnen.",
                                        "Zapamiętuje wybrany język, aby strony od razu wyświetlały się w nim.",
                                        "Запам'ятовує обрану мову, щоб сторінки одразу відкривалися нею.",
                                        "Recuerda el idioma que elegiste, para que las páginas se muestren así desde el principio.",
                                        "Pamatuje si zvolený jazyk, aby se stránky hned zobrazily v něm.",
                                        "Reține limba aleasă, astfel încât paginile să apară direct în ea.",
                                        "Megjegyzi a választott nyelvet, hogy az oldalak azonnal azon jelenjenek meg.",
                                        "Retient la langue choisie, pour que les pages s'affichent directement dedans."),
                                ONE_YEAR),
                        row("currency",
                                Translations.of(
                                        "Remembers your display currency so prices don't jump between pages.",
                                        "Merkt sich Ihre Anzeigewährung, damit Preise zwischen Seiten nicht springen.",
                                        "Запоминает валюту отображения, чтобы цены не менялись от страницы к странице.",
                                        "Ricorda la valuta di visualizzazione, così i prezzi non cambiano tra le pagine.",
                                        "Onthoudt je weergavevaluta zodat prijzen niet verspringen tussen pagina's.",
                                        "Zapamiętuje walutę wyświetlania, aby ceny nie zmieniały się między stronami.",
                                        "Запам'ятовує валюту відображення, щоб ціни не стрибали між сторінками.",
                                        "Recuerda tu moneda de visualización para que los precios no cambien entre páginas.",
                                        "Pamatuje si zobrazovanou měnu, aby ceny mezi stránkami neskákaly.",
                                        "Reține moneda de afișare, astfel încât prețurile să nu sară de la o pagină la alta.",
                                        "Megjegyzi a megjelenítési pénznemet, hogy az árak ne ugráljanak oldalanként.",
                                        "Retient votre devise d'affichage pour que les prix ne changent pas d'une page à l'autre."),
                                ONE_YEAR),
                        row("ACC",
                                Translations.of(
                                        "The accommodation you selected, used to rank nearby experiences.",
                                        "Die von Ihnen gewählte Unterkunft — damit wir Erlebnisse in der Nähe zuerst zeigen.",
                                        "Выбранное вами место проживания — чтобы показывать экскурсии поблизости.",
                                        "L'alloggio che hai scelto, usato per ordinare le esperienze vicine.",
                                        "Het gekozen verblijf, gebruikt om ervaringen in de buurt te rangschikken.",
                                        "Wybrane zakwaterowanie, używane do sortowania atrakcji w pobliżu.",
                                        "Обране вами житло — щоб показувати враження поблизу.",
                                        "El alojamiento que elegiste, usado para ordenar las experiencias cercanas.",
                                        "Vámi zvolené ubytování, podle kterého řadíme zážitky v okolí.",
                                        "Cazarea pe care ați ales-o, folosită pentru a ordona experiențele din apropiere.",
                                        "Az Ön által választott szállás, a közeli élmények rangsorolásához.",
                                        "L'hébergement que vous avez choisi, utilisé pour classer les expériences à proximité."),
                                THIRTY_DAYS),
                        row("ACC_LABEL",
                                Translations.of(
                                        "The readable name of that accommodation, so the search field survives a reload.",
                                        "Der lesbare Name dieser Unterkunft, damit das Suchfeld ein Neuladen übersteht.",
                                        "Читаемое название этого места, чтобы поле поиска пережило перезагрузку.",
                                        "Il nome leggibile di quell'alloggio, così il campo di ricerca sopravvive a un ricaricamento.",
                                        "De leesbare naam van dat verblijf, zodat het zoekveld een herlaad overleeft.",
                                        "Czytelna nazwa tego zakwaterowania, aby pole wyszukiwania przetrwało odświeżenie.",
                                        "Читана назва цього житла, щоб поле пошуку пережило перезавантаження.",
                                        "El nombre legible de ese alojamiento, para que el campo de búsqueda sobreviva a una recarga.",
                                        "Čitelný název tohoto ubytování, aby vyhledávací pole přežilo obnovení stránky.",
                                        "Numele lizibil al acelei cazări, astfel încât câmpul de căutare să supraviețuiască unei reîncărcări.",
                                        "A szállás olvasható neve, hogy a keresőmező túléljen egy újratöltést.",
                                        "Le nom lisible de cet hébergement, pour que le champ de recherche survive à un rechargement."),
                                THIRTY_DAYS),
                        row("cookie_consent",
                                Translations.of(
                                        "Remembers the cookie choice you made, so we ask once instead of on every page.",
                                        "Merkt sich Ihre Cookie-Entscheidung, damit wir einmal fragen statt auf jeder Seite.",
                                        "Запоминает ваш выбор о cookie, чтобы спросить один раз, а не на каждой странице.",
                                        "Ricorda la scelta sui cookie, così te lo chiediamo una volta e non a ogni pagina.",
                                        "Onthoudt je cookiekeuze, zodat we het één keer vragen en niet op elke pagina.",
                                        "Zapamiętuje Twój wybór dotyczący plików cookie, byśmy pytali raz, a nie na każdej stronie.",
                                        "Запам'ятовує ваш вибір щодо cookie, щоб запитати один раз, а не на кожній сторінці.",
                                        "Recuerda tu elección sobre las cookies, para preguntarte una vez y no en cada página.",
                                        "Pamatuje si vaši volbu ohledně cookies, abychom se ptali jednou, a ne na každé stránce.",
                                        "Reține alegerea dvs. privind cookie-urile, ca să întrebăm o singură dată, nu pe fiecare pagină.",
                                        "Megjegyzi a sütikkel kapcsolatos döntését, hogy egyszer kérdezzünk, ne minden oldalon.",
                                        "Retient votre choix concernant les cookies, pour ne demander qu'une fois et non à chaque page."),
                                ONE_YEAR),
                        row("lang_hint",
                                Translations.of(
                                        "A one-off note that we picked your language automatically, so the little "
                                                + "\"we set this for you\" message appears once and then never again.",
                                        "Ein einmaliger Vermerk, dass wir Ihre Sprache automatisch gewählt haben — "
                                                + "damit der Hinweis nur einmal erscheint.",
                                        "Одноразовая пометка, что язык выбран автоматически — чтобы уведомление "
                                                + "появилось один раз и больше не возвращалось.",
                                        "Una nota temporanea: abbiamo scelto la lingua automaticamente, così l'avviso "
                                                + "appare una sola volta.",
                                        "Een eenmalige notitie dat we je taal automatisch kozen, zodat de melding "
                                                + "één keer verschijnt.",
                                        "Jednorazowa notatka, że język wybraliśmy automatycznie, aby komunikat "
                                                + "pojawił się tylko raz.",
                                        "Одноразова позначка, що мову обрано автоматично, щоб повідомлення "
                                                + "з'явилося лише раз.",
                                        "Una nota puntual de que elegimos tu idioma automáticamente, para que el "
                                                + "aviso aparezca una sola vez.",
                                        "Jednorázová poznámka, že jsme jazyk zvolili automaticky, aby se hlášení "
                                                + "objevilo jen jednou.",
                                        "O notiță unică: am ales limba automat, astfel încât mesajul să apară o "
                                                + "singură dată.",
                                        "Egyszeri jelzés arról, hogy a nyelvet automatikusan választottuk, hogy az "
                                                + "üzenet csak egyszer jelenjen meg.",
                                        "Une note unique indiquant que nous avons choisi votre langue "
                                                + "automatiquement, pour que le message n'apparaisse qu'une fois."),
                                SESSION),
                        row("_ga",
                                Translations.of(
                                        "Google Analytics — tells one visitor's visits apart from another's. Set only "
                                                + "if you accept analytics, and deleted when you withdraw.",
                                        "Google Analytics — unterscheidet die Besuche verschiedener Personen. Wird "
                                                + "nur gesetzt, wenn Sie Analyse akzeptieren, und beim Widerruf gelöscht.",
                                        "Google Analytics — различает посещения разных пользователей. Устанавливается "
                                                + "только при согласии на аналитику и удаляется при отзыве.",
                                        "Google Analytics — distingue le visite di un utente da quelle di un altro. "
                                                + "Impostato solo se accetti le analisi, ed eliminato se revochi.",
                                        "Google Analytics — onderscheidt bezoeken van verschillende bezoekers. Alleen "
                                                + "geplaatst als je analyse accepteert, en verwijderd bij intrekking.",
                                        "Google Analytics — odróżnia wizyty różnych osób. Ustawiany tylko po zgodzie "
                                                + "na analitykę i usuwany po jej wycofaniu.",
                                        "Google Analytics — розрізняє візити різних відвідувачів. Встановлюється лише "
                                                + "за згоди на аналітику та видаляється після її відкликання.",
                                        "Google Analytics — distingue las visitas de un usuario de las de otro. Solo "
                                                + "se establece si aceptas la analítica y se elimina si la retiras.",
                                        "Google Analytics — rozlišuje návštěvy jednotlivých návštěvníků. Nastaví se "
                                                + "jen při souhlasu s analytikou a při odvolání se smaže.",
                                        "Google Analytics — deosebește vizitele unui vizitator de ale altuia. Se "
                                                + "setează doar dacă acceptați analiza și se șterge la retragere.",
                                        "Google Analytics — megkülönbözteti az egyes látogatók látogatásait. Csak "
                                                + "az analitika elfogadásakor jön létre, visszavonáskor törlődik.",
                                        "Google Analytics — distingue les visites d'un visiteur de celles d'un autre. "
                                                + "Déposé uniquement si vous acceptez la mesure d'audience, et supprimé en cas de retrait."),
                                TWO_YEARS),
                        row("_ga_*",
                                Translations.of(
                                        "Google Analytics — keeps the measurement session. Set only if you accept "
                                                + "analytics, and deleted when you withdraw.",
                                        "Google Analytics — hält die Messsitzung. Wird nur gesetzt, wenn Sie Analyse "
                                                + "akzeptieren, und beim Widerruf gelöscht.",
                                        "Google Analytics — хранит сеанс измерения. Устанавливается только при "
                                                + "согласии на аналитику и удаляется при отзыве.",
                                        "Google Analytics — mantiene la sessione di misurazione. Impostato solo se "
                                                + "accetti le analisi, ed eliminato se revochi.",
                                        "Google Analytics — bewaart de meetsessie. Alleen geplaatst als je analyse "
                                                + "accepteert, en verwijderd bij intrekking.",
                                        "Google Analytics — przechowuje sesję pomiarową. Ustawiany tylko po zgodzie "
                                                + "na analitykę i usuwany po jej wycofaniu.",
                                        "Google Analytics — зберігає сеанс вимірювання. Встановлюється лише за згоди "
                                                + "на аналітику та видаляється після її відкликання.",
                                        "Google Analytics — mantiene la sesión de medición. Solo se establece si "
                                                + "aceptas la analítica y se elimina si la retiras.",
                                        "Google Analytics — udržuje měřicí relaci. Nastaví se jen při souhlasu s "
                                                + "analytikou a při odvolání se smaže.",
                                        "Google Analytics — păstrează sesiunea de măsurare. Se setează doar dacă "
                                                + "acceptați analiza și se șterge la retragere.",
                                        "Google Analytics — tárolja a mérési munkamenetet. Csak az analitika "
                                                + "elfogadásakor jön létre, visszavonáskor törlődik.",
                                        "Google Analytics — conserve la session de mesure. Déposé uniquement si vous "
                                                + "acceptez la mesure d'audience, et supprimé en cas de retrait."),
                                TWO_YEARS)));
    }

    private static Row row(String name, Translated<String> purpose, Translated<String> lifetime) {
        return new Row(true, name, purpose, lifetime);
    }
}
