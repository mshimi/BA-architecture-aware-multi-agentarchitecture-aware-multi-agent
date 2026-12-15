package com.example.demo.content.internal.domain.pages.cookiespage;

import com.example.demo.content.internal.domain.pages.Clause;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The body of the cookie policy — the ordered {@link Clause}s explaining what is set and how to change it. Stable
 * {@link #key()} is {@code "cookiesClauses"}; the table of actual cookies is its own {@link CookieTable} section,
 * slotted in beneath the clause it argues for.
 *
 * <p>Translated into every language the storefront serves. A cookie policy is the one page a visitor may actually
 * need to act on — withdrawing consent, understanding what is stored — so leaving it in English for ten of twelve
 * audiences made the choice it describes unusable for most of them. The translations are faithful to the English,
 * which remains the reference text if the two ever disagree.
 *
 * <p>{@code {privacyEmail}} is substituted by the frontend; it must survive every translation verbatim, as must the
 * markdown link targets — only the link labels are translated.
 */
public record CookiesClauses(String key, boolean visible, List<Clause> clauses) implements Section {

    /** The stable section key for the cookie policy body. */
    public static final String KEY = "cookiesClauses";

    public CookiesClauses {
        clauses = clauses == null ? List.of() : List.copyOf(clauses);
    }

    /** The built-in default cookie policy — shown, seven clauses, the copy the storefront shipped with. */
    public static CookiesClauses defaults() {
        return new CookiesClauses(KEY, true, List.of(

                clause("promise",
                        Translations.of("Our promise, first",
                                "Unser Versprechen zuerst",
                                "Сначала — наше обещание",
                                "Prima di tutto, la nostra promessa",
                                "Eerst onze belofte",
                                "Najpierw nasza obietnica",
                                "Спершу — наша обіцянка",
                                "Primero, nuestra promesa",
                                "Nejprve náš slib",
                                "Mai întâi, promisiunea noastră",
                                "Először az ígéretünk",
                                "D'abord, notre promesse"),
                        Translations.of(
                                """
                                Most of what we save is simply what makes the site work **for you**: that you are \
                                signed in, what is in your cart, which language and currency you chose, and — if you \
                                picked one — the hotel we rank nearby experiences around. Those are set because \
                                without them there is no booking, so they are not something we can offer you a \
                                choice about.

                                Beyond that there is exactly one thing, and it is yours to decide: **analytics**, so \
                                we can see which pages help people and which get in the way.

                                **We never sell your data, and we set no advertising cookies.**""",
                                """
                                Das meiste, was wir speichern, ist schlicht das, was die Seite **für Sie** \
                                funktionieren lässt: dass Sie angemeldet sind, was in Ihrem Warenkorb liegt, welche \
                                Sprache und Währung Sie gewählt haben und — falls Sie eines angegeben haben — das \
                                Hotel, um das herum wir Erlebnisse sortieren. Diese Cookies werden gesetzt, weil es \
                                ohne sie keine Buchung gibt; darüber können wir Ihnen keine Wahl anbieten.

                                Darüber hinaus gibt es genau eine Sache, und die entscheiden Sie: **Analyse**, damit \
                                wir sehen, welche Seiten helfen und welche im Weg stehen.

                                **Wir verkaufen Ihre Daten nie und setzen keine Werbe-Cookies.**""",
                                """
                                Большая часть того, что мы сохраняем, — это просто то, благодаря чему сайт работает \
                                **для вас**: что вы вошли в аккаунт, что лежит в корзине, какой язык и валюту вы \
                                выбрали и — если вы его указали — отель, вокруг которого мы подбираем экскурсии. Эти \
                                файлы устанавливаются потому, что без них бронирование невозможно, поэтому здесь мы \
                                не можем предложить выбор.

                                Кроме этого есть ровно одна вещь, и решаете её вы: **аналитика**, чтобы мы видели, \
                                какие страницы помогают, а какие мешают.

                                **Мы никогда не продаём ваши данные и не используем рекламные файлы cookie.**""",
                                """
                                La maggior parte di ciò che salviamo è semplicemente ciò che fa funzionare il sito \
                                **per te**: che tu sia connesso, cosa c'è nel carrello, quale lingua e valuta hai \
                                scelto e — se ne hai indicato uno — l'hotel attorno a cui ordiniamo le esperienze. \
                                Questi cookie esistono perché senza di essi non c'è prenotazione, quindi su questo \
                                non possiamo offrirti una scelta.

                                Oltre a ciò c'è esattamente una cosa, e la decidi tu: le **analisi**, così vediamo \
                                quali pagine aiutano e quali intralciano.

                                **Non vendiamo mai i tuoi dati e non usiamo cookie pubblicitari.**""",
                                """
                                Het meeste dat we bewaren is simpelweg wat de site **voor jou** laat werken: dat je \
                                bent ingelogd, wat er in je winkelwagen zit, welke taal en valuta je koos en — als \
                                je er een koos — het hotel waaromheen we ervaringen rangschikken. Die worden \
                                geplaatst omdat er zonder hen geen boeking is; daarover kunnen we je geen keuze \
                                bieden.

                                Daarnaast is er precies één ding, en dat bepaal jij: **analyse**, zodat we zien \
                                welke pagina's helpen en welke in de weg zitten.

                                **We verkopen je gegevens nooit en plaatsen geen advertentiecookies.**""",
                                """
                                Większość tego, co zapisujemy, to po prostu to, dzięki czemu serwis działa **dla \
                                Ciebie**: że jesteś zalogowany, co masz w koszyku, jaki język i walutę wybrałeś \
                                oraz — jeśli go wskazałeś — hotel, wokół którego układamy atrakcje. Te pliki są \
                                ustawiane, bo bez nich nie ma rezerwacji, więc tutaj nie możemy dać Ci wyboru.

                                Poza tym jest dokładnie jedna rzecz i to Ty o niej decydujesz: **analityka**, \
                                abyśmy widzieli, które strony pomagają, a które przeszkadzają.

                                **Nigdy nie sprzedajemy Twoich danych i nie stosujemy plików reklamowych.**""",
                                """
                                Більшість із того, що ми зберігаємо, — це просто те, завдяки чому сайт працює **для \
                                вас**: що ви увійшли, що лежить у кошику, які мову й валюту ви обрали і — якщо ви \
                                його вказали — готель, довкола якого ми впорядковуємо враження. Ці файли \
                                встановлюються, бо без них бронювання неможливе, тож тут ми не можемо запропонувати \
                                вибір.

                                Крім цього є рівно одна річ, і вирішуєте її ви: **аналітика**, щоб ми бачили, які \
                                сторінки допомагають, а які заважають.

                                **Ми ніколи не продаємо ваші дані та не встановлюємо рекламних файлів cookie.**""",
                                """
                                La mayor parte de lo que guardamos es sencillamente lo que hace que el sitio \
                                funcione **para ti**: que has iniciado sesión, qué hay en tu carrito, qué idioma y \
                                moneda elegiste y — si indicaste uno — el hotel alrededor del cual ordenamos las \
                                experiencias. Se establecen porque sin ellas no hay reserva, así que aquí no podemos \
                                ofrecerte una elección.

                                Más allá de eso hay exactamente una cosa, y la decides tú: la **analítica**, para \
                                ver qué páginas ayudan y cuáles estorban.

                                **Nunca vendemos tus datos y no usamos cookies publicitarias.**""",
                                """
                                Většina toho, co ukládáme, je prostě to, díky čemu web funguje **pro vás**: že jste \
                                přihlášeni, co máte v košíku, jaký jazyk a měnu jste zvolili a — pokud jste jej \
                                zadali — hotel, kolem kterého řadíme zážitky. Tyto soubory se nastavují proto, že \
                                bez nich není rezervace, takže zde vám volbu nabídnout nemůžeme.

                                Kromě toho je tu přesně jedna věc a rozhodujete o ní vy: **analytika**, abychom \
                                viděli, které stránky pomáhají a které překážejí.

                                **Vaše údaje nikdy neprodáváme a nepoužíváme reklamní cookies.**""",
                                """
                                Cea mai mare parte din ceea ce salvăm este pur și simplu ceea ce face site-ul să \
                                funcționeze **pentru dvs.**: că sunteți autentificat, ce aveți în coș, ce limbă și \
                                monedă ați ales și — dacă ați indicat unul — hotelul în jurul căruia ordonăm \
                                experiențele. Acestea se setează pentru că fără ele nu există rezervare, așa că aici \
                                nu vă putem oferi o alegere.

                                Dincolo de asta există exact un lucru, iar decizia vă aparține: **analiza**, ca să \
                                vedem ce pagini ajută și care încurcă.

                                **Nu vă vindem niciodată datele și nu folosim cookie-uri publicitare.**""",
                                """
                                Amit tárolunk, az többnyire egyszerűen az, amitől az oldal **Önnek** működik: hogy \
                                be van jelentkezve, mi van a kosarában, milyen nyelvet és pénznemet választott, és — \
                                ha megadta — a szálloda, amely köré az élményeket rendezzük. Ezek azért jönnek \
                                létre, mert nélkülük nincs foglalás, így ebben nem tudunk választást kínálni.

                                Ezen túl pontosan egy dolog van, és arról Ön dönt: az **analitika**, hogy lássuk, \
                                mely oldalak segítenek és melyek vannak útban.

                                **Adatait soha nem adjuk el, és nem használunk hirdetési sütiket.**""",
                                """
                                L'essentiel de ce que nous conservons est simplement ce qui fait fonctionner le site \
                                **pour vous** : que vous soyez connecté, ce qu'il y a dans votre panier, la langue \
                                et la devise choisies et — si vous en avez indiqué un — l'hôtel autour duquel nous \
                                classons les expériences. Ces cookies existent parce que sans eux il n'y a pas de \
                                réservation ; nous ne pouvons donc pas vous offrir de choix là-dessus.

                                Au-delà, il y a exactement une chose, et elle vous revient : la **mesure \
                                d'audience**, pour voir quelles pages aident et lesquelles gênent.

                                **Nous ne vendons jamais vos données et ne déposons aucun cookie publicitaire.**""")),

                clause("no-trackers",
                        Translations.of("No advertising trackers",
                                "Keine Werbe-Tracker",
                                "Никаких рекламных трекеров",
                                "Nessun tracker pubblicitario",
                                "Geen advertentietrackers",
                                "Żadnych trackerów reklamowych",
                                "Жодних рекламних трекерів",
                                "Sin rastreadores publicitarios",
                                "Žádné reklamní sledovače",
                                "Fără urmăritoare publicitare",
                                "Semmilyen hirdetési nyomkövető",
                                "Aucun traceur publicitaire"),
                        Translations.of(
                                """
                                This site sets **no advertising cookies and no cross-site trackers**. Nothing here \
                                builds a profile of you to sell, and nothing follows you to other sites.

                                If you accept analytics, we use **Google Analytics**: it sets its own cookies \
                                (listed below) and sends usage data — pages viewed, roughly where from, which \
                                device — to Google. If you do not accept it, it is never loaded, and your browser \
                                never contacts Google at all.""",
                                """
                                Diese Seite setzt **keine Werbe-Cookies und keine seitenübergreifenden Tracker**. \
                                Hier entsteht kein Profil von Ihnen, das verkauft wird, und nichts folgt Ihnen auf \
                                andere Seiten.

                                Wenn Sie Analyse akzeptieren, verwenden wir **Google Analytics**: Es setzt eigene \
                                Cookies (unten aufgeführt) und sendet Nutzungsdaten — aufgerufene Seiten, ungefähre \
                                Herkunft, verwendetes Gerät — an Google. Lehnen Sie ab, wird es nie geladen, und Ihr \
                                Browser nimmt überhaupt keinen Kontakt zu Google auf.""",
                                """
                                Этот сайт не использует **рекламные файлы cookie и межсайтовые трекеры**. Здесь не \
                                собирается профиль для продажи, и ничто не следует за вами на другие сайты.

                                Если вы согласитесь на аналитику, мы используем **Google Analytics**: он \
                                устанавливает свои файлы cookie (перечислены ниже) и отправляет в Google данные об \
                                использовании — просмотренные страницы, примерный регион, устройство. Если вы не \
                                согласитесь, он никогда не загрузится, и ваш браузер вообще не обратится к Google.""",
                                """
                                Questo sito non usa **cookie pubblicitari né tracker cross-site**. Qui non si \
                                costruisce alcun profilo da vendere e nulla ti segue su altri siti.

                                Se accetti le analisi, usiamo **Google Analytics**: imposta i propri cookie \
                                (elencati sotto) e invia a Google dati d'uso — pagine viste, provenienza \
                                approssimativa, dispositivo. Se non accetti, non viene mai caricato e il tuo browser \
                                non contatta affatto Google.""",
                                """
                                Deze site plaatst **geen advertentiecookies en geen cross-site trackers**. Er wordt \
                                hier geen profiel van je opgebouwd om te verkopen, en niets volgt je naar andere \
                                sites.

                                Als je analyse accepteert, gebruiken we **Google Analytics**: het plaatst eigen \
                                cookies (hieronder vermeld) en stuurt gebruiksgegevens — bekeken pagina's, ruwe \
                                herkomst, apparaat — naar Google. Accepteer je niet, dan wordt het nooit geladen en \
                                neemt je browser helemaal geen contact op met Google.""",
                                """
                                Ta witryna nie stosuje **plików reklamowych ani trackerów międzywitrynowych**. Nie \
                                powstaje tu żaden profil na sprzedaż i nic nie śledzi Cię na innych stronach.

                                Jeśli zgodzisz się na analitykę, korzystamy z **Google Analytics**: ustawia własne \
                                pliki cookie (wymienione niżej) i wysyła do Google dane o korzystaniu — odwiedzone \
                                strony, przybliżone pochodzenie, urządzenie. Jeśli się nie zgodzisz, nigdy nie \
                                zostanie wczytany, a Twoja przeglądarka w ogóle nie skontaktuje się z Google.""",
                                """
                                Цей сайт не встановлює **рекламних файлів cookie та міжсайтових трекерів**. Тут не \
                                створюється профіль на продаж, і ніщо не стежить за вами на інших сайтах.

                                Якщо ви погодитеся на аналітику, ми використовуємо **Google Analytics**: він \
                                встановлює власні файли cookie (перелічені нижче) і надсилає до Google дані про \
                                використання — переглянуті сторінки, приблизне походження, пристрій. Якщо ви не \
                                погодитеся, він ніколи не завантажиться, і ваш браузер узагалі не звернеться до \
                                Google.""",
                                """
                                Este sitio no usa **cookies publicitarias ni rastreadores entre sitios**. Aquí no \
                                se construye ningún perfil para vender y nada te sigue a otros sitios.

                                Si aceptas la analítica, usamos **Google Analytics**: establece sus propias cookies \
                                (listadas abajo) y envía a Google datos de uso — páginas vistas, procedencia \
                                aproximada, dispositivo. Si no la aceptas, nunca se carga y tu navegador no contacta \
                                con Google en absoluto.""",
                                """
                                Tento web nenastavuje **žádné reklamní cookies ani sledovače napříč weby**. Nevzniká \
                                zde žádný profil na prodej a nic vás nesleduje na jiné stránky.

                                Pokud souhlasíte s analytikou, používáme **Google Analytics**: nastaví vlastní \
                                cookies (uvedené níže) a odesílá Googlu údaje o užívání — zobrazené stránky, \
                                přibližný původ, zařízení. Pokud nesouhlasíte, nikdy se nenačte a váš prohlížeč se \
                                s Googlem vůbec nespojí.""",
                                """
                                Acest site nu setează **cookie-uri publicitare și niciun urmăritor între site-uri**. \
                                Aici nu se construiește un profil de vânzare și nimic nu vă urmărește pe alte \
                                site-uri.

                                Dacă acceptați analiza, folosim **Google Analytics**: își setează propriile \
                                cookie-uri (enumerate mai jos) și trimite către Google date de utilizare — pagini \
                                vizualizate, proveniență aproximativă, dispozitiv. Dacă nu acceptați, nu este \
                                încărcat niciodată, iar browserul dvs. nu contactează deloc Google.""",
                                """
                                Ez az oldal **nem használ hirdetési sütiket és webhelyek közötti nyomkövetőket**. \
                                Itt nem épül eladható profil Önről, és semmi nem követi Önt más oldalakra.

                                Ha elfogadja az analitikát, **Google Analyticset** használunk: saját sütiket hoz \
                                létre (lentebb felsorolva), és használati adatokat küld a Google-nek — megtekintett \
                                oldalak, hozzávetőleges származás, eszköz. Ha nem fogadja el, soha nem töltődik be, \
                                és a böngészője egyáltalán nem lép kapcsolatba a Google-lel.""",
                                """
                                Ce site ne dépose **aucun cookie publicitaire ni traceur intersites**. Aucun profil \
                                n'est constitué ici pour être vendu, et rien ne vous suit sur d'autres sites.

                                Si vous acceptez la mesure d'audience, nous utilisons **Google Analytics** : il \
                                dépose ses propres cookies (listés ci-dessous) et envoie à Google des données \
                                d'usage — pages vues, provenance approximative, appareil. Si vous refusez, il n'est \
                                jamais chargé et votre navigateur ne contacte pas Google du tout."""),
                        Translations.of("Why there is a banner",
                                "Warum es ein Banner gibt",
                                "Почему есть баннер",
                                "Perché c'è un banner",
                                "Waarom er een banner is",
                                "Dlaczego jest baner",
                                "Чому є банер",
                                "Por qué hay un aviso",
                                "Proč je tu lišta",
                                "De ce există un banner",
                                "Miért van sáv",
                                "Pourquoi il y a une bannière"),
                        Translations.of(
                                """
                                Because that one choice is real. The necessary cookies are always on and we simply \
                                tell you about them; analytics runs only if you say yes. Choose **Only necessary** \
                                and everything on the site still works exactly the same.""",
                                """
                                Weil diese eine Entscheidung echt ist. Die notwendigen Cookies sind immer aktiv, \
                                darüber informieren wir Sie nur; die Analyse läuft nur, wenn Sie zustimmen. Wählen \
                                Sie **Nur notwendige**, funktioniert alles auf der Seite genau gleich.""",
                                """
                                Потому что этот выбор реальный. Необходимые файлы cookie включены всегда — о них мы \
                                просто сообщаем; аналитика работает, только если вы согласитесь. Выберите **Только \
                                необходимые**, и на сайте всё будет работать точно так же.""",
                                """
                                Perché quella scelta è reale. I cookie necessari sono sempre attivi e ti \
                                informiamo soltanto; le analisi partono solo se dici di sì. Scegli **Solo \
                                necessari** e sul sito funziona tutto esattamente come prima.""",
                                """
                                Omdat die ene keuze echt is. De noodzakelijke cookies staan altijd aan en daarover \
                                informeren we je alleen; analyse draait alleen als je ja zegt. Kies **Alleen \
                                noodzakelijke** en alles op de site werkt precies hetzelfde.""",
                                """
                                Ponieważ ten jeden wybór jest prawdziwy. Niezbędne pliki są zawsze włączone i tylko \
                                Cię o nich informujemy; analityka działa wyłącznie za Twoją zgodą. Wybierz **Tylko \
                                niezbędne**, a wszystko w serwisie działa dokładnie tak samo.""",
                                """
                                Бо цей вибір справжній. Необхідні файли cookie ввімкнені завжди — про них ми лише \
                                повідомляємо; аналітика працює тільки за вашої згоди. Оберіть **Лише необхідні**, і \
                                все на сайті працюватиме точно так само.""",
                                """
                                Porque esa elección es real. Las cookies necesarias están siempre activas y solo te \
                                informamos de ellas; la analítica funciona únicamente si dices que sí. Elige **Solo \
                                las necesarias** y todo el sitio sigue funcionando igual.""",
                                """
                                Protože ta jedna volba je skutečná. Nezbytné cookies jsou vždy zapnuté a jen vás o \
                                nich informujeme; analytika běží pouze s vaším souhlasem. Zvolte **Jen nezbytné** a \
                                na webu funguje úplně všechno stejně.""",
                                """
                                Pentru că acea alegere este reală. Cookie-urile necesare sunt mereu active și doar \
                                vă informăm despre ele; analiza rulează numai dacă acceptați. Alegeți **Doar cele \
                                necesare** și tot site-ul funcționează exact la fel.""",
                                """
                                Mert az az egy döntés valódi. A szükséges sütik mindig aktívak, ezekről csak \
                                tájékoztatjuk; az analitika csak akkor fut, ha igent mond. Válassza a **Csak a \
                                szükségesek** lehetőséget, és az oldalon minden pontosan ugyanúgy működik.""",
                                """
                                Parce que ce choix-là est réel. Les cookies nécessaires sont toujours actifs et nous \
                                ne faisons que vous en informer ; la mesure d'audience ne s'exécute que si vous \
                                acceptez. Choisissez **Uniquement nécessaires** et tout le site fonctionne \
                                exactement pareil.""")),

                clause("what",
                        Translations.of("What we remember, and why",
                                "Was wir uns merken — und warum",
                                "Что мы запоминаем и зачем",
                                "Cosa ricordiamo, e perché",
                                "Wat we onthouden, en waarom",
                                "Co zapamiętujemy i dlaczego",
                                "Що ми запам'ятовуємо і навіщо",
                                "Qué recordamos, y por qué",
                                "Co si pamatujeme a proč",
                                "Ce reținem și de ce",
                                "Mit jegyzünk meg, és miért",
                                "Ce que nous retenons, et pourquoi"),
                        Translations.of(
                                """
                                A cookie is a small note the site keeps on your device so it can remember something \
                                between pages. Ours remember exactly the things you would expect a good travel site \
                                to remember:

                                - **Your session** — so you stay signed in and your cart survives from page to page.
                                - **Your language and currency** — so pages greet you the same way every time.
                                - **Your chosen hotel** — so we can show experiences near where you are actually staying.
                                - **Your cookie choice itself** — so the banner asks once rather than on every page.
                                - **Analytics, only if you agreed** — how the site is used, never who you are.

                                The table below lists each one, in plain words. There is nothing between the \
                                lines — the table is the whole story.""",
                                """
                                Ein Cookie ist eine kleine Notiz, die die Seite auf Ihrem Gerät hinterlegt, um sich \
                                zwischen Seiten etwas zu merken. Unsere merken sich genau das, was man von einer \
                                guten Reiseseite erwartet:

                                - **Ihre Sitzung** — damit Sie angemeldet bleiben und Ihr Warenkorb erhalten bleibt.
                                - **Sprache und Währung** — damit Seiten Sie jedes Mal gleich begrüßen.
                                - **Ihr gewähltes Hotel** — damit wir Erlebnisse dort zeigen, wo Sie wirklich wohnen.
                                - **Ihre Cookie-Entscheidung selbst** — damit das Banner einmal fragt statt auf jeder Seite.
                                - **Analyse, nur mit Ihrer Zustimmung** — wie die Seite genutzt wird, nie wer Sie sind.

                                Die Tabelle unten listet jedes einzelne auf, in klaren Worten. Zwischen den Zeilen \
                                steht nichts — die Tabelle ist die ganze Geschichte.""",
                                """
                                Cookie — это небольшая заметка, которую сайт хранит на вашем устройстве, чтобы \
                                помнить что-то между страницами. Наши помнят ровно то, чего ждёшь от хорошего \
                                туристического сайта:

                                - **Ваш сеанс** — чтобы вы оставались в аккаунте, а корзина не терялась.
                                - **Язык и валюта** — чтобы страницы каждый раз встречали вас одинаково.
                                - **Выбранный отель** — чтобы показывать экскурсии рядом с местом проживания.
                                - **Сам ваш выбор о cookie** — чтобы баннер спрашивал один раз, а не на каждой странице.
                                - **Аналитика, только с вашего согласия** — как используется сайт, но никогда кто вы.

                                В таблице ниже перечислено каждое — простыми словами. Между строк ничего нет: \
                                таблица и есть вся история.""",
                                """
                                Un cookie è una piccola nota che il sito conserva sul tuo dispositivo per ricordare \
                                qualcosa tra una pagina e l'altra. I nostri ricordano esattamente ciò che ti \
                                aspetteresti da un buon sito di viaggi:

                                - **La tua sessione** — così resti connesso e il carrello sopravvive di pagina in pagina.
                                - **Lingua e valuta** — così le pagine ti accolgono sempre allo stesso modo.
                                - **L'hotel che hai scelto** — così mostriamo esperienze vicine a dove alloggi davvero.
                                - **La tua scelta sui cookie** — così il banner chiede una volta e non a ogni pagina.
                                - **Le analisi, solo se hai acconsentito** — come viene usato il sito, mai chi sei.

                                La tabella qui sotto le elenca tutte, in parole semplici. Non c'è nulla tra le \
                                righe: la tabella è tutta la storia.""",
                                """
                                Een cookie is een klein notitieblaadje dat de site op je apparaat bewaart om iets \
                                tussen pagina's te onthouden. De onze onthouden precies wat je van een goede \
                                reissite verwacht:

                                - **Je sessie** — zodat je ingelogd blijft en je winkelwagen bewaard blijft.
                                - **Je taal en valuta** — zodat pagina's je elke keer hetzelfde begroeten.
                                - **Je gekozen hotel** — zodat we ervaringen tonen bij waar je echt verblijft.
                                - **Je cookiekeuze zelf** — zodat de banner één keer vraagt en niet op elke pagina.
                                - **Analyse, alleen als je akkoord ging** — hoe de site wordt gebruikt, nooit wie je bent.

                                De tabel hieronder somt ze allemaal op, in gewone taal. Er staat niets tussen de \
                                regels — de tabel is het hele verhaal.""",
                                """
                                Plik cookie to mała notatka, którą serwis przechowuje na Twoim urządzeniu, by \
                                pamiętać coś między stronami. Nasze pamiętają dokładnie to, czego oczekujesz od \
                                dobrego serwisu podróżniczego:

                                - **Twoją sesję** — abyś pozostał zalogowany, a koszyk przetrwał.
                                - **Język i walutę** — aby strony za każdym razem witały Cię tak samo.
                                - **Wybrany hotel** — abyśmy pokazywali atrakcje blisko miejsca pobytu.
                                - **Sam Twój wybór dotyczący cookie** — aby baner pytał raz, a nie na każdej stronie.
                                - **Analitykę, tylko za Twoją zgodą** — jak korzysta się z serwisu, nigdy kim jesteś.

                                Tabela poniżej wymienia każdy z nich, po ludzku. Między wierszami nie ma nic — \
                                tabela to cała historia.""",
                                """
                                Файл cookie — це невелика нотатка, яку сайт зберігає на вашому пристрої, щоб \
                                пам'ятати щось між сторінками. Наші пам'ятають саме те, чого очікуєш від хорошого \
                                туристичного сайту:

                                - **Ваш сеанс** — щоб ви залишалися в системі, а кошик не зникав.
                                - **Мову та валюту** — щоб сторінки щоразу вітали вас однаково.
                                - **Обраний готель** — щоб показувати враження поруч із місцем проживання.
                                - **Сам ваш вибір щодо cookie** — щоб банер питав один раз, а не на кожній сторінці.
                                - **Аналітику, лише за вашої згоди** — як використовується сайт, але ніколи хто ви.

                                Таблиця нижче перелічує кожен із них простими словами. Між рядками немає нічого — \
                                таблиця і є вся історія.""",
                                """
                                Una cookie es una pequeña nota que el sitio guarda en tu dispositivo para recordar \
                                algo entre páginas. Las nuestras recuerdan justo lo que esperarías de un buen sitio \
                                de viajes:

                                - **Tu sesión** — para que sigas con la sesión iniciada y tu carrito no se pierda.
                                - **Tu idioma y moneda** — para que las páginas te reciban siempre igual.
                                - **Tu hotel elegido** — para mostrarte experiencias cerca de donde te alojas.
                                - **Tu propia elección sobre cookies** — para preguntarte una vez y no en cada página.
                                - **Analítica, solo si lo aceptaste** — cómo se usa el sitio, nunca quién eres.

                                La tabla de abajo las enumera todas, en palabras sencillas. No hay nada entre \
                                líneas: la tabla es toda la historia.""",
                                """
                                Cookie je malá poznámka, kterou si web ukládá na vaše zařízení, aby si mezi \
                                stránkami něco pamatoval. Ty naše si pamatují přesně to, co od dobrého cestovního \
                                webu čekáte:

                                - **Vaši relaci** — abyste zůstali přihlášeni a košík přežil z stránky na stránku.
                                - **Jazyk a měnu** — aby vás stránky pokaždé přivítaly stejně.
                                - **Zvolený hotel** — abychom ukázali zážitky tam, kde skutečně bydlíte.
                                - **Vaši volbu ohledně cookies** — aby se lišta ptala jednou, a ne na každé stránce.
                                - **Analytiku, jen pokud jste souhlasili** — jak se web používá, nikdy kdo jste.

                                Tabulka níže vypisuje každou z nich srozumitelně. Mezi řádky nic není — tabulka je \
                                celý příběh.""",
                                """
                                Un cookie este o mică notiță pe care site-ul o păstrează pe dispozitivul dvs. ca să \
                                rețină ceva de la o pagină la alta. Ale noastre rețin exact ce ați aștepta de la un \
                                site de călătorii bun:

                                - **Sesiunea dvs.** — ca să rămâneți autentificat și coșul să supraviețuiască.
                                - **Limba și moneda** — ca paginile să vă întâmpine de fiecare dată la fel.
                                - **Hotelul ales** — ca să arătăm experiențe aproape de unde stați cu adevărat.
                                - **Însăși alegerea dvs. privind cookie-urile** — ca bannerul să întrebe o dată, nu pe fiecare pagină.
                                - **Analiza, doar dacă ați acceptat** — cum este folosit site-ul, niciodată cine sunteți.

                                Tabelul de mai jos le enumeră pe fiecare, pe înțelesul tuturor. Nu există nimic \
                                printre rânduri — tabelul este toată povestea.""",
                                """
                                A süti egy apró feljegyzés, amelyet az oldal az eszközén tárol, hogy megjegyezzen \
                                valamit az oldalak között. A mieink pontosan azt jegyzik meg, amit egy jó utazási \
                                oldaltól elvárna:

                                - **A munkamenetét** — hogy bejelentkezve maradjon és a kosara megmaradjon.
                                - **A nyelvet és pénznemet** — hogy az oldalak mindig ugyanúgy fogadják.
                                - **A választott szállodát** — hogy a valódi szállása közeli élményeket mutassuk.
                                - **Magát a süti-döntését** — hogy a sáv egyszer kérdezzen, ne minden oldalon.
                                - **Analitikát, csak ha hozzájárult** — hogyan használják az oldalt, sosem azt, hogy Ön kicsoda.

                                Az alábbi táblázat mindegyiket felsorolja, egyszerű szavakkal. A sorok között nincs \
                                semmi — a táblázat a teljes történet.""",
                                """
                                Un cookie est une petite note que le site conserve sur votre appareil pour se \
                                souvenir de quelque chose d'une page à l'autre. Les nôtres retiennent exactement ce \
                                qu'on attend d'un bon site de voyage :

                                - **Votre session** — pour rester connecté et garder votre panier de page en page.
                                - **Votre langue et devise** — pour que les pages vous accueillent toujours pareil.
                                - **Votre hôtel choisi** — pour montrer des expériences près de votre lieu de séjour.
                                - **Votre choix de cookies lui-même** — pour ne demander qu'une fois, pas à chaque page.
                                - **La mesure d'audience, seulement si vous l'avez acceptée** — comment le site est utilisé, jamais qui vous êtes.

                                Le tableau ci-dessous les liste toutes, en clair. Il n'y a rien entre les lignes : \
                                le tableau, c'est toute l'histoire.""")),

                clause("choice",
                        Translations.of("Changing your mind",
                                "Ihre Meinung ändern",
                                "Если вы передумали",
                                "Se cambi idea",
                                "Van gedachten veranderen",
                                "Gdy zmienisz zdanie",
                                "Якщо ви передумали",
                                "Si cambias de opinión",
                                "Když si to rozmyslíte",
                                "Dacă vă răzgândiți",
                                "Ha meggondolja magát",
                                "Changer d'avis"),
                        Translations.of(
                                """
                                Use **Cookie settings** at the bottom of any page. The same banner opens, and \
                                whatever you choose takes effect immediately: turn analytics off and we delete its \
                                cookies there and then. Withdrawing is deliberately the same single click as \
                                agreeing was.

                                You can also clear or block cookies in your browser:

                                - **Chrome** — Settings › Privacy and security › Third-party cookies
                                - **Safari** — Settings › Privacy › Manage Website Data
                                - **Firefox** — Settings › Privacy & Security › Cookies and Site Data
                                - **Edge** — Settings › Cookies and site permissions

                                Clearing them signs you out and empties your cart — that is where those live — and \
                                we will ask about analytics again, because your answer was stored in a cookie too.""",
                                """
                                Nutzen Sie **Cookie-Einstellungen** unten auf jeder Seite. Es öffnet sich dasselbe \
                                Banner, und Ihre Wahl gilt sofort: Schalten Sie die Analyse ab, löschen wir deren \
                                Cookies auf der Stelle. Der Widerruf ist bewusst derselbe eine Klick wie die \
                                Zustimmung.

                                Sie können Cookies auch im Browser löschen oder blockieren:

                                - **Chrome** — Einstellungen › Datenschutz und Sicherheit › Cookies von Drittanbietern
                                - **Safari** — Einstellungen › Datenschutz › Website-Daten verwalten
                                - **Firefox** — Einstellungen › Datenschutz & Sicherheit › Cookies und Website-Daten
                                - **Edge** — Einstellungen › Cookies und Websiteberechtigungen

                                Das meldet Sie ab und leert Ihren Warenkorb — dort leben diese Daten — und wir \
                                fragen erneut nach der Analyse, denn auch Ihre Antwort lag in einem Cookie.""",
                                """
                                Откройте **Настройки cookie** внизу любой страницы. Появится тот же баннер, и ваш \
                                выбор вступит в силу сразу: отключите аналитику — и мы тут же удалим её файлы. \
                                Отзыв — это намеренно тот же один клик, что и согласие.

                                Вы также можете удалить или заблокировать cookie в браузере:

                                - **Chrome** — Настройки › Конфиденциальность и безопасность › Сторонние файлы cookie
                                - **Safari** — Настройки › Конфиденциальность › Управление данными сайтов
                                - **Firefox** — Настройки › Приватность и защита › Куки и данные сайтов
                                - **Edge** — Настройки › Файлы cookie и разрешения сайтов

                                После этого вы выйдете из аккаунта и корзина опустеет — они хранятся именно там — \
                                и мы снова спросим про аналитику, ведь ваш ответ тоже лежал в cookie.""",
                                """
                                Usa **Impostazioni cookie** in fondo a qualsiasi pagina. Si apre lo stesso banner e \
                                la tua scelta ha effetto subito: disattiva le analisi e ne cancelliamo i cookie \
                                all'istante. Revocare è di proposito lo stesso singolo clic dell'accettare.

                                Puoi anche cancellare o bloccare i cookie dal browser:

                                - **Chrome** — Impostazioni › Privacy e sicurezza › Cookie di terze parti
                                - **Safari** — Impostazioni › Privacy › Gestisci dati dei siti web
                                - **Firefox** — Impostazioni › Privacy e sicurezza › Cookie e dati dei siti web
                                - **Edge** — Impostazioni › Cookie e autorizzazioni sito

                                Cancellandoli esci dall'account e svuoti il carrello — vivono lì — e ti \
                                richiederemo delle analisi, perché anche la tua risposta era in un cookie.""",
                                """
                                Gebruik **Cookie-instellingen** onderaan elke pagina. Dezelfde banner opent en je \
                                keuze werkt meteen: zet je analyse uit, dan verwijderen we de bijbehorende cookies \
                                ter plekke. Intrekken is bewust dezelfde ene klik als akkoord gaan.

                                Je kunt cookies ook wissen of blokkeren in je browser:

                                - **Chrome** — Instellingen › Privacy en beveiliging › Cookies van derden
                                - **Safari** — Instellingen › Privacy › Websitegegevens beheren
                                - **Firefox** — Instellingen › Privacy & beveiliging › Cookies en websitegegevens
                                - **Edge** — Instellingen › Cookies en site-machtigingen

                                Wissen logt je uit en leegt je winkelwagen — daar wonen ze — en we vragen opnieuw \
                                naar analyse, want ook je antwoord stond in een cookie.""",
                                """
                                Skorzystaj z **Ustawień plików cookie** na dole każdej strony. Otworzy się ten sam \
                                baner, a Twój wybór zadziała natychmiast: wyłącz analitykę, a od razu usuniemy jej \
                                pliki. Wycofanie zgody to celowo to samo jedno kliknięcie co jej udzielenie.

                                Możesz też usunąć lub zablokować pliki cookie w przeglądarce:

                                - **Chrome** — Ustawienia › Prywatność i bezpieczeństwo › Pliki cookie innych firm
                                - **Safari** — Ustawienia › Prywatność › Zarządzaj danymi witryn
                                - **Firefox** — Ustawienia › Prywatność i bezpieczeństwo › Ciasteczka i dane stron
                                - **Edge** — Ustawienia › Pliki cookie i uprawnienia witryny

                                Usunięcie wyloguje Cię i opróżni koszyk — tam właśnie mieszkają — a o analitykę \
                                zapytamy ponownie, bo Twoja odpowiedź też była w pliku cookie.""",
                                """
                                Скористайтеся **Налаштуваннями файлів cookie** внизу будь-якої сторінки. \
                                Відкриється той самий банер, і ваш вибір подіє одразу: вимкніть аналітику — і ми \
                                тут же видалимо її файли. Відкликання — це навмисно той самий один клік, що й згода.

                                Ви також можете видалити чи заблокувати cookie у браузері:

                                - **Chrome** — Налаштування › Конфіденційність і безпека › Сторонні файли cookie
                                - **Safari** — Налаштування › Конфіденційність › Керування даними сайтів
                                - **Firefox** — Налаштування › Приватність і захист › Куки та дані сайтів
                                - **Edge** — Налаштування › Файли cookie та дозволи сайтів

                                Після цього ви вийдете з облікового запису, а кошик спорожніє — вони живуть саме \
                                там — і ми знову запитаємо про аналітику, адже ваша відповідь теж була в cookie.""",
                                """
                                Usa **Configuración de cookies** al final de cualquier página. Se abre el mismo \
                                aviso y tu elección surte efecto de inmediato: desactiva la analítica y borramos sus \
                                cookies al momento. Retirar el consentimiento es, a propósito, el mismo clic que \
                                darlo.

                                También puedes borrar o bloquear cookies en tu navegador:

                                - **Chrome** — Configuración › Privacidad y seguridad › Cookies de terceros
                                - **Safari** — Ajustes › Privacidad › Gestionar datos de sitios web
                                - **Firefox** — Ajustes › Privacidad y seguridad › Cookies y datos del sitio
                                - **Edge** — Configuración › Cookies y permisos del sitio

                                Al borrarlas se cierra tu sesión y se vacía tu carrito — ahí viven — y te \
                                volveremos a preguntar por la analítica, porque tu respuesta también estaba en una \
                                cookie.""",
                                """
                                Použijte **Nastavení cookies** v patičce kterékoli stránky. Otevře se stejná lišta \
                                a vaše volba platí okamžitě: vypněte analytiku a její cookies hned smažeme. Odvolání \
                                je záměrně stejné jediné kliknutí jako souhlas.

                                Cookies můžete také smazat nebo blokovat v prohlížeči:

                                - **Chrome** — Nastavení › Ochrana soukromí a zabezpečení › Soubory cookie třetích stran
                                - **Safari** — Nastavení › Soukromí › Spravovat data webů
                                - **Firefox** — Nastavení › Soukromí a zabezpečení › Cookies a data stránek
                                - **Edge** — Nastavení › Soubory cookie a oprávnění webu

                                Smazáním se odhlásíte a vyprázdní se košík — bydlí právě tam — a na analytiku se \
                                zeptáme znovu, protože i vaše odpověď byla v cookie.""",
                                """
                                Folosiți **Setări cookie** din subsolul oricărei pagini. Se deschide același banner, \
                                iar alegerea dvs. are efect imediat: dezactivați analiza și îi ștergem cookie-urile \
                                pe loc. Retragerea este, intenționat, același singur clic ca acordul.

                                Puteți de asemenea șterge sau bloca cookie-urile în browser:

                                - **Chrome** — Setări › Confidențialitate și securitate › Cookie-uri terțe
                                - **Safari** — Setări › Confidențialitate › Gestionare date site-uri
                                - **Firefox** — Setări › Confidențialitate și securitate › Cookie-uri și date site
                                - **Edge** — Setări › Cookie-uri și permisiuni site

                                Ștergerea vă deconectează și vă golește coșul — acolo stau — iar despre analiză vă \
                                vom întreba din nou, pentru că și răspunsul dvs. era într-un cookie.""",
                                """
                                Használja a **Cookie-beállítások** hivatkozást bármelyik oldal alján. Ugyanaz a sáv \
                                nyílik meg, és a választása azonnal érvényes: kapcsolja ki az analitikát, és a \
                                sütijeit rögtön töröljük. A visszavonás szándékosan ugyanaz az egyetlen kattintás, \
                                mint a hozzájárulás volt.

                                A sütiket a böngészőjében is törölheti vagy letilthatja:

                                - **Chrome** — Beállítások › Adatvédelem és biztonság › Harmadik féltől származó sütik
                                - **Safari** — Beállítások › Adatvédelem › Webhelyadatok kezelése
                                - **Firefox** — Beállítások › Adatvédelem és biztonság › Sütik és oldaladatok
                                - **Edge** — Beállítások › Cookie-k és webhelyengedélyek

                                A törlés kijelentkezteti és kiüríti a kosarát — ezek ott laknak —, az analitikáról \
                                pedig újra kérdezünk, mert a válasza is egy sütiben volt.""",
                                """
                                Utilisez **Paramètres des cookies** en bas de n'importe quelle page. La même \
                                bannière s'ouvre et votre choix prend effet immédiatement : désactivez la mesure \
                                d'audience et nous supprimons ses cookies sur-le-champ. Retirer son accord est \
                                volontairement le même clic unique que le donner.

                                Vous pouvez aussi effacer ou bloquer les cookies dans votre navigateur :

                                - **Chrome** — Paramètres › Confidentialité et sécurité › Cookies tiers
                                - **Safari** — Réglages › Confidentialité › Gérer les données de sites web
                                - **Firefox** — Paramètres › Vie privée et sécurité › Cookies et données de sites
                                - **Edge** — Paramètres › Cookies et autorisations de site

                                Les effacer vous déconnecte et vide votre panier — c'est là qu'ils vivent — et nous \
                                redemanderons pour la mesure d'audience, car votre réponse était elle aussi dans un \
                                cookie.""")),

                clause("third-parties",
                        Translations.of("Third parties: our payment provider, and analytics if you allow it",
                                "Dritte: unser Zahlungsdienstleister — und Analyse, wenn Sie es erlauben",
                                "Третьи стороны: платёжный провайдер и аналитика, если вы разрешите",
                                "Terze parti: il nostro fornitore di pagamenti e le analisi, se le permetti",
                                "Derden: onze betaalprovider, en analyse als je dat toestaat",
                                "Podmioty trzecie: nasz dostawca płatności i analityka, jeśli na nią zezwolisz",
                                "Треті сторони: платіжний провайдер і аналітика, якщо ви дозволите",
                                "Terceros: nuestro proveedor de pagos y la analítica, si la permites",
                                "Třetí strany: náš platební poskytovatel a analytika, pokud ji povolíte",
                                "Terți: procesatorul nostru de plăți și analiza, dacă o permiteți",
                                "Harmadik felek: a fizetési szolgáltatónk és az analitika, ha engedélyezi",
                                "Tiers : notre prestataire de paiement, et la mesure d'audience si vous l'autorisez"),
                        Translations.of(
                                """
                                When you pay, our payment provider sets its own cookies inside the checkout — needed \
                                to process the payment securely and to detect fraud, and governed by their policy. \
                                We never see your full card details.

                                The only other third party is **Google Analytics**, and only after you accept it. \
                                Nobody else sets anything on this site.""",
                                """
                                Beim Bezahlen setzt unser Zahlungsdienstleister im Checkout eigene Cookies — nötig, \
                                um die Zahlung sicher abzuwickeln und Betrug zu erkennen, und geregelt durch dessen \
                                Richtlinie. Ihre vollständigen Kartendaten sehen wir nie.

                                Der einzige weitere Dritte ist **Google Analytics**, und nur, nachdem Sie zugestimmt \
                                haben. Sonst setzt niemand etwas auf dieser Seite.""",
                                """
                                При оплате наш платёжный провайдер устанавливает в оформлении заказа собственные \
                                файлы cookie — они нужны для безопасной обработки платежа и выявления мошенничества \
                                и регулируются его политикой. Полные данные вашей карты мы не видим никогда.

                                Единственная другая третья сторона — **Google Analytics**, и только после вашего \
                                согласия. Больше на этом сайте не устанавливает ничего никто.""",
                                """
                                Quando paghi, il nostro fornitore di pagamenti imposta i propri cookie nel \
                                checkout — servono a elaborare il pagamento in sicurezza e a rilevare le frodi, e \
                                sono regolati dalla sua informativa. Non vediamo mai i dati completi della tua carta.

                                L'unica altra terza parte è **Google Analytics**, e solo dopo che l'hai accettata. \
                                Nessun altro imposta nulla su questo sito.""",
                                """
                                Als je betaalt, plaatst onze betaalprovider eigen cookies in het afrekenproces — \
                                nodig om de betaling veilig te verwerken en fraude te detecteren, en geregeld door \
                                hun beleid. Je volledige kaartgegevens zien we nooit.

                                De enige andere derde partij is **Google Analytics**, en alleen nadat je die hebt \
                                geaccepteerd. Niemand anders plaatst iets op deze site.""",
                                """
                                Podczas płatności nasz dostawca płatności ustawia w kasie własne pliki cookie — \
                                potrzebne do bezpiecznej obsługi płatności i wykrywania oszustw, regulowane jego \
                                polityką. Nigdy nie widzimy pełnych danych Twojej karty.

                                Jedynym innym podmiotem trzecim jest **Google Analytics**, i tylko po Twojej \
                                zgodzie. Nikt inny nie ustawia tu niczego.""",
                                """
                                Під час оплати наш платіжний провайдер встановлює в оформленні замовлення власні \
                                файли cookie — вони потрібні для безпечної обробки платежу та виявлення шахрайства \
                                й регулюються його політикою. Повних даних вашої картки ми не бачимо ніколи.

                                Єдина інша третя сторона — **Google Analytics**, і лише після вашої згоди. Більше \
                                на цьому сайті ніхто нічого не встановлює.""",
                                """
                                Cuando pagas, nuestro proveedor de pagos establece sus propias cookies dentro del \
                                pago — necesarias para procesarlo de forma segura y detectar fraude, y regidas por \
                                su política. Nunca vemos los datos completos de tu tarjeta.

                                El único otro tercero es **Google Analytics**, y solo después de que lo aceptes. \
                                Nadie más establece nada en este sitio.""",
                                """
                                Když platíte, náš platební poskytovatel nastaví v pokladně vlastní cookies — jsou \
                                potřeba k bezpečnému zpracování platby a odhalení podvodů a řídí se jeho zásadami. \
                                Úplné údaje vaší karty nikdy nevidíme.

                                Jedinou další třetí stranou je **Google Analytics**, a to až poté, co jej přijmete. \
                                Nikdo jiný zde nic nenastavuje.""",
                                """
                                Când plătiți, procesatorul nostru de plăți setează propriile cookie-uri în pagina de \
                                plată — necesare pentru procesarea sigură și detectarea fraudei, guvernate de \
                                politica sa. Nu vedem niciodată datele complete ale cardului dvs.

                                Singurul alt terț este **Google Analytics**, și doar după ce îl acceptați. Nimeni \
                                altcineva nu setează nimic pe acest site.""",
                                """
                                Fizetéskor a fizetési szolgáltatónk saját sütiket helyez el a pénztárban — ezek a \
                                biztonságos feldolgozáshoz és a csalásfelderítéshez kellenek, és az ő szabályzata \
                                vonatkozik rájuk. A teljes kártyaadatait soha nem látjuk.

                                Az egyetlen további harmadik fél a **Google Analytics**, és csak azután, hogy \
                                elfogadta. Rajtuk kívül senki nem helyez el itt semmit.""",
                                """
                                Lors du paiement, notre prestataire dépose ses propres cookies dans le tunnel — \
                                nécessaires au traitement sécurisé et à la détection de fraude, et régis par sa \
                                politique. Nous ne voyons jamais vos coordonnées bancaires complètes.

                                Le seul autre tiers est **Google Analytics**, et uniquement après votre \
                                acceptation. Personne d'autre ne dépose quoi que ce soit sur ce site.""")),

                clause("changes",
                        Translations.of("If this ever changes",
                                "Falls sich das je ändert",
                                "Если что-то изменится",
                                "Se un giorno cambierà",
                                "Als dit ooit verandert",
                                "Jeśli kiedyś się to zmieni",
                                "Якщо це колись зміниться",
                                "Si esto cambia alguna vez",
                                "Pokud se to někdy změní",
                                "Dacă acest lucru se schimbă vreodată",
                                "Ha ez valaha megváltozik",
                                "Si cela venait à changer"),
                        Translations.of(
                                """
                                Should we ever add a cookie, this page changes first and the date at the top moves. \
                                If a change ever meant real tracking, we would ask you properly before anything \
                                runs — that is a promise, not a setting.""",
                                """
                                Sollten wir je ein Cookie hinzufügen, ändert sich zuerst diese Seite und das Datum \
                                oben rückt vor. Bedeutete eine Änderung je echtes Tracking, würden wir Sie richtig \
                                fragen, bevor irgendetwas läuft — das ist ein Versprechen, keine Einstellung.""",
                                """
                                Если мы когда-нибудь добавим файл cookie, сначала изменится эта страница, а дата \
                                вверху сдвинется. Если изменение когда-либо будет означать настоящую слежку, мы \
                                спросим вас как положено, прежде чем что-либо запустится, — это обещание, а не \
                                настройка.""",
                                """
                                Se un giorno aggiungessimo un cookie, cambierebbe prima questa pagina e la data in \
                                alto si sposterebbe. Se un cambiamento significasse tracciamento vero, te lo \
                                chiederemmo come si deve prima che parta qualsiasi cosa — è una promessa, non \
                                un'impostazione.""",
                                """
                                Mochten we ooit een cookie toevoegen, dan verandert eerst deze pagina en schuift de \
                                datum bovenaan op. Als een wijziging ooit echte tracking zou betekenen, vragen we \
                                het je netjes voordat er iets draait — dat is een belofte, geen instelling.""",
                                """
                                Gdybyśmy kiedyś dodali plik cookie, najpierw zmieni się ta strona, a data u góry \
                                się przesunie. Gdyby zmiana kiedykolwiek oznaczała prawdziwe śledzenie, zapytamy \
                                Cię jak należy, zanim cokolwiek ruszy — to obietnica, nie ustawienie.""",
                                """
                                Якщо ми колись додамо файл cookie, спершу зміниться ця сторінка, а дата вгорі \
                                посунеться. Якщо зміна колись означатиме справжнє стеження, ми запитаємо вас як \
                                належить, перш ніж щось запуститься, — це обіцянка, а не налаштування.""",
                                """
                                Si algún día añadimos una cookie, primero cambia esta página y la fecha de arriba \
                                se mueve. Si un cambio supusiera rastreo de verdad, te lo preguntaríamos como es \
                                debido antes de que nada se ejecute — es una promesa, no un ajuste.""",
                                """
                                Pokud bychom někdy přidali cookie, změní se nejdřív tato stránka a datum nahoře se \
                                posune. Kdyby změna někdy znamenala skutečné sledování, zeptali bychom se vás \
                                pořádně dřív, než cokoli poběží — to je slib, ne nastavení.""",
                                """
                                Dacă vom adăuga vreodată un cookie, se schimbă mai întâi această pagină, iar data \
                                de sus se mută. Dacă o schimbare ar însemna vreodată urmărire reală, v-am întreba \
                                cum se cuvine înainte să ruleze ceva — este o promisiune, nu o setare.""",
                                """
                                Ha valaha új sütit vezetnénk be, előbb ez az oldal változik, és a fenti dátum \
                                elmozdul. Ha egy változás valaha valódi nyomkövetést jelentene, rendesen \
                                megkérdeznénk, mielőtt bármi elindul — ez ígéret, nem beállítás.""",
                                """
                                Si nous ajoutions un jour un cookie, cette page changerait d'abord et la date en \
                                haut avancerait. Si un changement impliquait un véritable pistage, nous vous \
                                demanderions correctement avant que quoi que ce soit ne s'exécute — c'est une \
                                promesse, pas un réglage.""")),

                clause("contact",
                        Translations.of("Questions",
                                "Fragen",
                                "Вопросы",
                                "Domande",
                                "Vragen",
                                "Pytania",
                                "Запитання",
                                "Preguntas",
                                "Dotazy",
                                "Întrebări",
                                "Kérdések",
                                "Questions"),
                        Translations.of(
                                """
                                Email [{privacyEmail}](mailto:{privacyEmail}) and a person will answer — this is \
                                the same inbox as for any data-protection request.

                                Our [privacy policy](/privacy) explains what we do with personal data more broadly, \
                                and the [imprint](/imprint) has our full company details.""",
                                """
                                Schreiben Sie an [{privacyEmail}](mailto:{privacyEmail}) — ein Mensch antwortet. Es \
                                ist dasselbe Postfach wie für jede Datenschutzanfrage.

                                Unsere [Datenschutzerklärung](/privacy) erklärt umfassender, was wir mit \
                                personenbezogenen Daten tun, und das [Impressum](/imprint) enthält unsere \
                                vollständigen Firmenangaben.""",
                                """
                                Напишите на [{privacyEmail}](mailto:{privacyEmail}) — ответит человек. Это тот же \
                                ящик, что и для любых запросов по защите данных.

                                Наша [политика конфиденциальности](/privacy) подробнее объясняет, что мы делаем с \
                                персональными данными, а в [выходных данных](/imprint) — полные сведения о компании.""",
                                """
                                Scrivi a [{privacyEmail}](mailto:{privacyEmail}) e ti risponderà una persona — è la \
                                stessa casella usata per qualsiasi richiesta sulla protezione dei dati.

                                La nostra [informativa sulla privacy](/privacy) spiega più in generale cosa \
                                facciamo con i dati personali, e le [note legali](/imprint) contengono i dati \
                                completi della società.""",
                                """
                                Mail naar [{privacyEmail}](mailto:{privacyEmail}) en een mens antwoordt — dit is \
                                dezelfde inbox als voor elk gegevensbeschermingsverzoek.

                                Ons [privacybeleid](/privacy) legt breder uit wat we met persoonsgegevens doen, en \
                                het [colofon](/imprint) bevat onze volledige bedrijfsgegevens.""",
                                """
                                Napisz na [{privacyEmail}](mailto:{privacyEmail}) — odpowie człowiek. To ta sama \
                                skrzynka co dla każdego wniosku dotyczącego ochrony danych.

                                Nasza [polityka prywatności](/privacy) szerzej wyjaśnia, co robimy z danymi \
                                osobowymi, a [nota prawna](/imprint) zawiera pełne dane firmy.""",
                                """
                                Напишіть на [{privacyEmail}](mailto:{privacyEmail}) — відповість людина. Це та сама \
                                скринька, що й для будь-якого запиту щодо захисту даних.

                                Наша [політика конфіденційності](/privacy) докладніше пояснює, що ми робимо з \
                                персональними даними, а [вихідні дані](/imprint) містять повні відомості про \
                                компанію.""",
                                """
                                Escribe a [{privacyEmail}](mailto:{privacyEmail}) y te responderá una persona — es \
                                el mismo buzón que para cualquier solicitud de protección de datos.

                                Nuestra [política de privacidad](/privacy) explica de forma más amplia qué hacemos \
                                con los datos personales, y el [aviso legal](/imprint) contiene los datos completos \
                                de la empresa.""",
                                """
                                Napište na [{privacyEmail}](mailto:{privacyEmail}) a odpoví vám člověk — je to \
                                stejná schránka jako pro jakoukoli žádost týkající se ochrany údajů.

                                Naše [zásady ochrany osobních údajů](/privacy) vysvětlují šířeji, co s osobními \
                                údaji děláme, a [tiráž](/imprint) obsahuje úplné údaje o společnosti.""",
                                """
                                Scrieți la [{privacyEmail}](mailto:{privacyEmail}) și vă va răspunde un om — este \
                                aceeași căsuță ca pentru orice solicitare privind protecția datelor.

                                [Politica noastră de confidențialitate](/privacy) explică mai pe larg ce facem cu \
                                datele personale, iar [nota legală](/imprint) conține datele complete ale firmei.""",
                                """
                                Írjon a [{privacyEmail}](mailto:{privacyEmail}) címre, és ember válaszol — ez \
                                ugyanaz a postafiók, mint bármely adatvédelmi kérelem esetén.

                                [Adatvédelmi tájékoztatónk](/privacy) tágabban elmagyarázza, mit teszünk a \
                                személyes adatokkal, az [impresszum](/imprint) pedig a teljes cégadatokat \
                                tartalmazza.""",
                                """
                                Écrivez à [{privacyEmail}](mailto:{privacyEmail}) et une personne vous répondra — \
                                c'est la même boîte que pour toute demande de protection des données.

                                Notre [politique de confidentialité](/privacy) explique plus largement ce que nous \
                                faisons des données personnelles, et les [mentions légales](/imprint) contiennent \
                                les coordonnées complètes de la société."""))));
    }

    private static Clause clause(String anchor, Translated<String> heading, Translated<String> body) {
        return new Clause(true, anchor, heading, body);
    }

    private static Clause clause(String anchor, Translated<String> heading, Translated<String> body,
            Translated<String> calloutTitle, Translated<String> calloutBody) {
        return new Clause(true, anchor, heading, body, new Clause.Callout(calloutTitle, calloutBody));
    }
}
