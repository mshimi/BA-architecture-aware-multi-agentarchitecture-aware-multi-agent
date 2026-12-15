package com.example.demo.content.internal.domain.pages.layoutpage;

import com.example.demo.content.internal.domain.pages.Link;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * The consent banner shown until a visitor has answered it. Stable {@link #key()} is {@code "cookieBanner"}.
 *
 * <p>The cookie policy has always documented a choice ("use the cookie settings link in the footer at any time to
 * change or withdraw it") that nothing implemented — the site described a consent mechanism it did not have. This is
 * the copy for the one that does.
 *
 * <p>The two buttons are deliberately equally weighted, and the storefront renders them that way: under § 25 TTDSG
 * refusing must be as easy as agreeing, so a design that buries the refusal is not merely unfriendly, it is the
 * thing the rule exists to prevent.
 *
 * <p>They read "accept all" and "only necessary" rather than accept/decline, because declining is not on offer for
 * a session cookie: the necessary ones are set either way, and a button saying "decline" beside a site that still
 * stores your language would describe something that did not happen. The body must name what the optional half
 * actually is — consent to an unnamed purpose is not consent — which today means Google Analytics.
 */
public record CookieBanner(String key, boolean visible, Translated<String> heading, Translated<String> body,
        Translated<String> acceptLabel, Translated<String> declineLabel, Link policyCta) implements Section {

    /** The stable section key for the cookie banner. */
    public static final String KEY = "cookieBanner";

    /** The built-in default cookie banner — shown, copy in every language. */
    public static CookieBanner defaults() {
        return new CookieBanner(
                KEY,
                true,
                Translations.of("Cookies, briefly", "Kurz zu Cookies", "Коротко о cookie", "Due parole sui cookie",
                        "Kort over cookies", "Krótko o ciasteczkach", "Коротко про cookie", "Sobre las cookies",
                        "Krátce o cookies", "Pe scurt despre cookie-uri", "Röviden a sütikről",
                        "Les cookies, en bref"),
                Translations.of(
                        "Necessary cookies keep you signed in and remember your language, currency and cart — without them booking does not work. With your consent we also use Google Analytics, to see how the site is used. You can change your choice any time under Cookie settings.",
                        "Notwendige Cookies halten dich angemeldet und merken sich Sprache, Währung und Warenkorb – ohne sie funktioniert keine Buchung. Mit deiner Zustimmung nutzen wir zusätzlich Google Analytics, um zu sehen, wie die Seite genutzt wird. Deine Wahl kannst du jederzeit unter „Cookie-Einstellungen“ ändern.",
                        "Необходимые cookie сохраняют ваш вход, язык, валюту и корзину — без них бронирование не работает. С вашего согласия мы также используем Google Analytics, чтобы видеть, как используется сайт. Изменить выбор можно в любой момент в «Настройках файлов cookie».",
                        "I cookie necessari ti tengono connesso e ricordano lingua, valuta e carrello — senza di essi non si prenota. Con il tuo consenso usiamo anche Google Analytics, per vedere come viene usato il sito. Puoi cambiare scelta quando vuoi in Impostazioni cookie.",
                        "Noodzakelijke cookies houden je ingelogd en onthouden je taal, valuta en winkelmandje — zonder die kun je niet boeken. Met jouw toestemming gebruiken we ook Google Analytics, om te zien hoe de site wordt gebruikt. Je kunt je keuze altijd wijzigen bij Cookie-instellingen.",
                        "Niezbędne ciasteczka trzymają Cię zalogowanym i pamiętają język, walutę i koszyk — bez nich nie ma rezerwacji. Za Twoją zgodą korzystamy też z Google Analytics, aby widzieć, jak używany jest serwis. Wybór możesz zmienić w każdej chwili w Ustawieniach plików cookie.",
                        "Необхідні cookie зберігають ваш вхід, мову, валюту та кошик — без них бронювання не працює. За вашої згоди ми також використовуємо Google Analytics, щоб бачити, як використовується сайт. Змінити вибір можна будь-коли в «Налаштуваннях файлів cookie».",
                        "Las cookies necesarias mantienen tu sesión y recuerdan idioma, moneda y carrito — sin ellas no hay reserva. Con tu consentimiento usamos también Google Analytics, para ver cómo se usa el sitio. Puedes cambiar tu elección cuando quieras en Configuración de cookies.",
                        "Nezbytné cookies vás drží přihlášené a pamatují si jazyk, měnu a košík — bez nich rezervace nefunguje. S vaším souhlasem používáme také Google Analytics, abychom viděli, jak se web používá. Volbu můžete kdykoli změnit v Nastavení cookies.",
                        "Cookie-urile necesare te țin conectat și rețin limba, moneda și coșul — fără ele nu poți rezerva. Cu acordul tău folosim și Google Analytics, ca să vedem cum este folosit site-ul. Îți poți schimba alegerea oricând din Setări cookie.",
                        "A szükséges sütik bejelentkezve tartanak, és megjegyzik a nyelvet, a pénznemet és a kosarat — nélkülük nincs foglalás. Hozzájárulásoddal Google Analyticset is használunk, hogy lássuk, hogyan használják az oldalt. Döntésedet bármikor módosíthatod a Cookie-beállításokban.",
                        "Les cookies nécessaires vous gardent connecté et retiennent votre langue, votre devise et votre panier — sans eux, pas de réservation. Avec votre accord, nous utilisons aussi Google Analytics, pour voir comment le site est utilisé. Vous pouvez changer votre choix à tout moment dans Paramètres des cookies."),
                Translations.of("Accept all", "Alle akzeptieren", "Принять все", "Accetta tutti", "Alles accepteren",
                        "Akceptuj wszystkie", "Прийняти всі", "Aceptar todas", "Přijmout vše", "Acceptă toate",
                        "Összes elfogadása", "Tout accepter"),
                Translations.of("Only necessary", "Nur notwendige", "Только необходимые", "Solo necessari",
                        "Alleen noodzakelijke", "Tylko niezbędne", "Лише необхідні", "Solo las necesarias",
                        "Jen nezbytné", "Doar cele necesare", "Csak a szükségesek", "Uniquement nécessaires"),
                new Link(Translations.of("How we use cookies", "Wie wir Cookies nutzen", "Как мы используем cookie",
                        "Come usiamo i cookie", "Hoe wij cookies gebruiken", "Jak używamy ciasteczek",
                        "Як ми використовуємо cookie", "Cómo usamos las cookies", "Jak používáme cookies",
                        "Cum folosim cookie-urile", "Hogyan használjuk a sütiket", "Comment nous utilisons les cookies"),
                        "/cookies", false));
    }
}
