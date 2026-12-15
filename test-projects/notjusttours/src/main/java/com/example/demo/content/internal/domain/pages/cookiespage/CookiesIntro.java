package com.example.demo.content.internal.domain.pages.cookiespage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * The cookie policy <strong>header</strong> — the navy hero above the clauses: {@code eyebrow} / {@code title} /
 * {@code intro} and the revision stamp. Stable {@link #key()} is {@code "cookiesIntro"}.
 */
public record CookiesIntro(String key, boolean visible, Translated<String> eyebrow, Translated<String> title,
        Translated<String> intro, Translated<String> lastUpdated) implements Section {

    /** The stable section key for the cookie policy header. */
    public static final String KEY = "cookiesIntro";

    /** The built-in default cookie policy header — shown, carrying the copy the storefront shipped with. */
    public static CookiesIntro defaults() {
        return new CookiesIntro(
                KEY,
                true,
                Translations.of("Legal", "Rechtliches", "Правовая информация", "Note legali", "Juridisch",
                        "Informacje prawne", "Правова інформація", "Aviso legal", "Právní informace",
                        "Informații legale", "Jogi információk", "Mentions légales"),
                Translations.of("Cookies, in plain words",
                        "Cookies, verständlich erklärt",
                        "Файлы cookie простыми словами",
                        "I cookie, in parole semplici",
                        "Cookies, in gewone taal",
                        "Pliki cookie, po ludzku",
                        "Файли cookie простими словами",
                        "Las cookies, en palabras sencillas",
                        "Cookies srozumitelně",
                        "Cookie-urile, pe înțelesul tuturor",
                        "Sütik, egyszerűen",
                        "Les cookies, en clair"),
                Translations.of(
                        "We remember the small things that make planning a trip work — your sign-in, your cart, "
                                + "your language — and, only if you agree, how the site is used. Nothing is sold, "
                                + "nothing follows you around the internet, and this page shows you all of it.",
                        "Wir merken uns die Kleinigkeiten, die Ihre Reiseplanung möglich machen — Ihre Anmeldung, "
                                + "Ihren Warenkorb, Ihre Sprache — und, nur mit Ihrer Zustimmung, wie die Seite "
                                + "genutzt wird. Nichts wird verkauft, nichts folgt Ihnen durchs Internet, und "
                                + "diese Seite zeigt Ihnen alles davon.",
                        "Мы запоминаем мелочи, которые помогают спланировать поездку — вход, корзину, язык — и, "
                                + "только с вашего согласия, то, как используется сайт. Ничего не продаётся, ничего "
                                + "не следует за вами по интернету, и на этой странице показано всё.",
                        "Ricordiamo le piccole cose che rendono possibile pianificare un viaggio — il tuo accesso, "
                                + "il carrello, la lingua — e, solo se acconsenti, come viene usato il sito. Nulla "
                                + "viene venduto, nulla ti segue in rete, e questa pagina te lo mostra tutto.",
                        "We onthouden de kleine dingen die reisplannen mogelijk maken — je login, je winkelwagen, "
                                + "je taal — en, alleen met je toestemming, hoe de site wordt gebruikt. Niets wordt "
                                + "verkocht, niets volgt je over het internet, en deze pagina laat je alles zien.",
                        "Zapamiętujemy drobiazgi, dzięki którym planowanie podróży działa — Twoje logowanie, "
                                + "koszyk, język — oraz, wyłącznie za Twoją zgodą, sposób korzystania z serwisu. "
                                + "Nic nie jest sprzedawane, nic nie śledzi Cię w sieci, a ta strona pokazuje "
                                + "wszystko.",
                        "Ми запам'ятовуємо дрібниці, які роблять планування подорожі можливим — ваш вхід, кошик, "
                                + "мову — і, лише за вашої згоди, як використовується сайт. Нічого не продається, "
                                + "ніщо не стежить за вами в інтернеті, і ця сторінка показує все.",
                        "Recordamos las pequeñas cosas que hacen posible planificar un viaje — tu sesión, tu "
                                + "carrito, tu idioma — y, solo si lo aceptas, cómo se usa el sitio. Nada se vende, "
                                + "nada te sigue por internet, y esta página te lo muestra todo.",
                        "Pamatujeme si maličkosti, díky nimž plánování cesty funguje — vaše přihlášení, košík, "
                                + "jazyk — a jen s vaším souhlasem také to, jak se web používá. Nic se neprodává, "
                                + "nic vás nesleduje po internetu a tato stránka vám ukáže vše.",
                        "Reținem lucrurile mărunte care fac posibilă planificarea unei călătorii — autentificarea, "
                                + "coșul, limba — și, doar dacă sunteți de acord, modul în care este folosit site-ul. "
                                + "Nimic nu se vinde, nimic nu vă urmărește pe internet, iar această pagină vă arată "
                                + "totul.",
                        "Megjegyezzük azokat az apróságokat, amelyektől az utazástervezés működik — a "
                                + "bejelentkezését, a kosarát, a nyelvét —, és csak az Ön hozzájárulásával azt is, "
                                + "hogyan használják az oldalt. Semmit nem adunk el, semmi nem követi Önt az "
                                + "interneten, és ezen az oldalon mindent megmutatunk.",
                        "Nous retenons les petites choses qui font fonctionner la préparation d'un voyage — votre "
                                + "connexion, votre panier, votre langue — et, uniquement avec votre accord, la "
                                + "façon dont le site est utilisé. Rien n'est vendu, rien ne vous suit sur "
                                + "internet, et cette page vous montre tout."),
                // Moves whenever the policy changes — the "changes" clause promises exactly that, so it is part of
                // editing the text, not an afterthought. Written the way each language writes a date.
                Translations.of("13 August 2026", "13. August 2026", "13 августа 2026 г.", "13 agosto 2026",
                        "13 augustus 2026", "13 sierpnia 2026", "13 серпня 2026 р.", "13 de agosto de 2026",
                        "13. srpna 2026", "13 august 2026", "2026. augusztus 13.", "13 août 2026"));
    }
}
