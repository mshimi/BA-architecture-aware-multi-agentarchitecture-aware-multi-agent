package com.example.demo.content.internal.domain.pages.homepage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The home page <strong>how-it-works</strong> section — section {@code eyebrow} / {@code heading} / {@code subheading},
 * a list of numbered {@link Step}s, and a closing {@link Assurance} bar. Its stable {@link #key()} is
 * {@code "howItWorks"}; the whole section toggles via {@code visible}; each step toggles independently and the list is
 * add / remove / reorder at runtime. English copy mirrors the storefront's current section; {@link #defaults()} fills
 * the other languages.
 */
public record HowItWorks(String key, boolean visible, Translated<String> eyebrow, Translated<String> heading,
        Translated<String> subheading, List<Step> steps, Assurance assurance) implements Section {

    /** The stable section key for the how-it-works block. */
    public static final String KEY = "howItWorks";

    /**
     * One numbered step — independently hideable, with a frontend {@code icon} key (e.g. {@code "search"}) and
     * translatable {@code title} / {@code body}.
     */
    public record Step(boolean visible, int number, String icon, Translated<String> title, Translated<String> body) {
    }

    /** The reassurance bar under the steps — a translatable {@code title} + {@code body}. */
    public record Assurance(Translated<String> title, Translated<String> body) {
    }

    /** The built-in default how-it-works section — shown, four steps, copy in every language. */
    public static HowItWorks defaults() {
        return new HowItWorks(
                KEY,
                true,
                Translations.of("How it works",
                        "So funktioniert's",
                        "Как это работает",
                        "Come funziona",
                        "Zo werkt het",
                        "Jak to działa",
                        "Як це працює",
                        "Cómo funciona",
                        "Jak to funguje",
                        "Cum funcționează",
                        "Hogyan működik",
                        "Comment ça marche"),
                Translations.of("Book your adventure in four simple steps",
                        "Buchen Sie Ihr Abenteuer in vier einfachen Schritten",
                        "Забронируйте приключение в четыре простых шага",
                        "Prenota la tua avventura in quattro semplici passi",
                        "Boek je avontuur in vier eenvoudige stappen",
                        "Zarezerwuj swoją przygodę w czterech prostych krokach",
                        "Забронюйте свою пригоду за чотири прості кроки",
                        "Reserva tu aventura en cuatro sencillos pasos",
                        "Rezervujte si dobrodružství ve čtyřech jednoduchých krocích",
                        "Rezervă-ți aventura în patru pași simpli",
                        "Foglald le a kalandod négy egyszerű lépésben",
                        "Réservez votre aventure en quatre étapes simples"),
                Translations.of("No accounts, no hassle — from browsing to your inbox in minutes.",
                        "Keine Konten, kein Aufwand – vom Stöbern bis zur Bestätigung in Minuten.",
                        "Без аккаунтов и хлопот — от выбора до письма на почте за минуты.",
                        "Nessun account, nessuna complicazione — dalla ricerca alla tua email in pochi minuti.",
                        "Geen account, geen gedoe — van bladeren tot je inbox in enkele minuten.",
                        "Bez kont, bez formalności — od przeglądania do skrzynki w kilka minut.",
                        "Без акаунтів і клопоту — від перегляду до листа на пошті за хвилини.",
                        "Sin cuentas ni complicaciones: de la búsqueda a tu correo en minutos.",
                        "Žádné účty, žádné starosti — od prohlížení po e-mail během pár minut.",
                        "Fără conturi, fără bătăi de cap — de la căutare la e-mail în câteva minute.",
                        "Nincs regisztráció, nincs bonyodalom — a böngészéstől az e-mailig percek alatt.",
                        "Sans compte, sans souci — de la recherche à votre boîte mail en quelques minutes."),
                List.of(
                        step(1, "search",
                                Translations.of("Find your experience", "Finden Sie Ihr Erlebnis",
                                        "Найдите своё впечатление", "Trova la tua esperienza", "Vind je ervaring",
                                        "Znajdź swoje przeżycie", "Знайдіть свою пригоду", "Encuentra tu experiencia",
                                        "Najděte svůj zážitek", "Găsește-ți experiența", "Találd meg az élményed",
                                        "Trouvez votre expérience"),
                                Translations.of("Browse curated excursions and transfers by destination and date.",
                                        "Durchstöbern Sie ausgewählte Ausflüge und Transfers nach Ziel und Datum.",
                                        "Выбирайте отобранные экскурсии и трансферы по направлению и дате.",
                                        "Sfoglia escursioni e transfer selezionati per destinazione e data.",
                                        "Blader door geselecteerde excursies en transfers op bestemming en datum.",
                                        "Przeglądaj wybrane wycieczki i transfery według miejsca i daty.",
                                        "Обирайте відібрані екскурсії та трансфери за напрямком і датою.",
                                        "Explora excursiones y traslados seleccionados por destino y fecha.",
                                        "Procházejte vybrané výlety a transfery podle destinace a data.",
                                        "Răsfoiește excursii și transferuri selectate după destinație și dată.",
                                        "Böngéssz válogatott kirándulások és transzferek között cél és dátum szerint.",
                                        "Parcourez des excursions et transferts sélectionnés par destination et date.")),
                        step(2, "calendar",
                                Translations.of("Book in seconds", "In Sekunden buchen", "Бронируйте за секунды",
                                        "Prenota in pochi secondi", "Boek in seconden", "Zarezerwuj w kilka sekund",
                                        "Бронюйте за секунди", "Reserva en segundos", "Rezervujte během sekund",
                                        "Rezervă în câteva secunde", "Foglalj másodpercek alatt",
                                        "Réservez en quelques secondes"),
                                Translations.of("Pick a time, add guests, and confirm — no account needed.",
                                        "Zeit wählen, Gäste hinzufügen und bestätigen – ganz ohne Konto.",
                                        "Выберите время, добавьте гостей и подтвердите — без аккаунта.",
                                        "Scegli l'orario, aggiungi gli ospiti e conferma — senza account.",
                                        "Kies een tijd, voeg gasten toe en bevestig — geen account nodig.",
                                        "Wybierz godzinę, dodaj gości i potwierdź — bez konta.",
                                        "Виберіть час, додайте гостей і підтвердьте — без акаунта.",
                                        "Elige la hora, añade viajeros y confirma: sin cuenta.",
                                        "Vyberte čas, přidejte hosty a potvrďte — bez účtu.",
                                        "Alege ora, adaugă invitații și confirmă — fără cont.",
                                        "Válassz időpontot, add meg a vendégeket és erősítsd meg — fiók nélkül.",
                                        "Choisissez l'heure, ajoutez des voyageurs et confirmez — sans compte.")),
                        step(3, "ticket",
                                Translations.of("Get instant confirmation", "Sofortige Bestätigung erhalten",
                                        "Получите мгновенное подтверждение", "Ricevi conferma immediata",
                                        "Ontvang directe bevestiging", "Otrzymaj natychmiastowe potwierdzenie",
                                        "Отримайте миттєве підтвердження", "Recibe confirmación inmediata",
                                        "Získejte okamžité potvrzení", "Primește confirmare instantanee",
                                        "Kapj azonnali visszaigazolást", "Recevez une confirmation instantanée"),
                                Translations.of("Your voucher lands in your inbox right away.",
                                        "Ihr Voucher landet sofort in Ihrem Postfach.",
                                        "Ваш ваучер сразу приходит на почту.",
                                        "Il tuo voucher arriva subito nella tua email.",
                                        "Je voucher komt meteen in je inbox.",
                                        "Twój voucher od razu trafia na skrzynkę.",
                                        "Ваш ваучер одразу надходить на пошту.",
                                        "Tu bono llega al instante a tu correo.",
                                        "Váš voucher dorazí ihned do vaší schránky.",
                                        "Voucherul tău ajunge imediat în e-mail.",
                                        "A voucher azonnal megérkezik a postaládádba.",
                                        "Votre bon arrive aussitôt dans votre boîte mail.")),
                        step(4, "smile",
                                Translations.of("Enjoy your trip", "Genießen Sie Ihre Reise",
                                        "Наслаждайтесь поездкой", "Goditi il tuo viaggio", "Geniet van je reis",
                                        "Ciesz się podróżą", "Насолоджуйтесь подорожжю", "Disfruta tu viaje",
                                        "Užijte si výlet", "Bucură-te de călătorie", "Élvezd az utazást",
                                        "Profitez de votre voyage"),
                                Translations.of("Meet your local guide and make memories.",
                                        "Treffen Sie Ihren lokalen Guide und sammeln Sie Erinnerungen.",
                                        "Встречайте местного гида и создавайте воспоминания.",
                                        "Incontra la tua guida locale e crea ricordi.",
                                        "Ontmoet je lokale gids en maak herinneringen.",
                                        "Poznaj lokalnego przewodnika i twórz wspomnienia.",
                                        "Зустріньте місцевого гіда та створюйте спогади.",
                                        "Conoce a tu guía local y crea recuerdos.",
                                        "Potkejte svého místního průvodce a vytvářejte vzpomínky.",
                                        "Cunoaște-ți ghidul local și adună amintiri.",
                                        "Ismerd meg a helyi idegenvezetőd és gyűjts emlékeket.",
                                        "Rencontrez votre guide local et créez des souvenirs."))),
                new Assurance(
                        Translations.of("Booked with confidence", "Sorgenfrei gebucht",
                                "Бронирование с уверенностью", "Prenota in tutta sicurezza", "Met vertrouwen geboekt",
                                "Rezerwacja z pełnym zaufaniem", "Бронювання з упевненістю", "Reserva con confianza",
                                "Rezervace s jistotou", "Rezervat cu încredere", "Foglalj magabiztosan",
                                "Réservez en toute confiance"),
                        Translations.of(
                                "Every experience is verified, every payment secured, and our team is one message away if plans change.",
                                "Jedes Erlebnis ist geprüft, jede Zahlung gesichert, und unser Team ist nur eine Nachricht entfernt, falls sich Pläne ändern.",
                                "Каждое впечатление проверено, каждый платёж защищён, а наша команда всегда на связи, если планы изменятся.",
                                "Ogni esperienza è verificata, ogni pagamento è sicuro e il nostro team è a un messaggio di distanza se i piani cambiano.",
                                "Elke ervaring is geverifieerd, elke betaling beveiligd, en ons team staat voor je klaar als plannen veranderen.",
                                "Każde przeżycie jest zweryfikowane, każda płatność zabezpieczona, a nasz zespół jest w zasięgu wiadomości, jeśli plany się zmienią.",
                                "Кожна пригода перевірена, кожен платіж захищений, а наша команда завжди на зв'язку, якщо плани зміняться.",
                                "Cada experiencia está verificada, cada pago protegido, y nuestro equipo está a un mensaje de distancia si tus planes cambian.",
                                "Každý zážitek je ověřený, každá platba zabezpečená a náš tým je na dosah zprávy, pokud se plány změní.",
                                "Fiecare experiență este verificată, fiecare plată securizată, iar echipa noastră este la un mesaj distanță dacă planurile se schimbă.",
                                "Minden élmény ellenőrzött, minden fizetés biztonságos, és csapatunk egy üzenetnyire van, ha változnának a terveid.",
                                "Chaque expérience est vérifiée, chaque paiement sécurisé, et notre équipe est à un message près si vos plans changent.")));
    }

    private static Step step(int number, String icon, Translated<String> title, Translated<String> body) {
        return new Step(true, number, icon, title, body);
    }
}
