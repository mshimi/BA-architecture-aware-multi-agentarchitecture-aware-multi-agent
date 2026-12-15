package com.example.demo.content.internal.domain.pages.layoutpage;

import com.example.demo.content.internal.domain.pages.Link;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * What a visitor reads when a URL does not resolve. Stable {@link #key()} is {@code "notFound"}.
 *
 * <p>Until now there was no global not-found route at all, so a mistyped or expired link fell through to the
 * framework's default page: no header, no footer, no way back into the site, and untranslated. A dead link is often
 * an excursion that was unpublished — the reader is a customer, not a lost crawler.
 */
public record NotFoundContent(String key, boolean visible, Translated<String> eyebrow, Translated<String> heading,
        Translated<String> body, Link primaryCta, Link secondaryCta) implements Section {

    /** The stable section key for the not-found copy. */
    public static final String KEY = "notFound";

    /** The built-in default not-found copy — shown, copy in every language. */
    public static NotFoundContent defaults() {
        return new NotFoundContent(
                KEY,
                true,
                Translations.of("404", "404", "404", "404", "404", "404", "404", "404", "404", "404", "404", "404"),
                Translations.of("This page has sailed", "Diese Seite ist abgefahren", "Эта страница уплыла",
                        "Questa pagina è salpata", "Deze pagina is uitgevaren", "Ta strona odpłynęła",
                        "Ця сторінка відпливла", "Esta página ha zarpado", "Tato stránka odplula",
                        "Această pagină a plecat", "Ez az oldal elhajózott", "Cette page a levé l'ancre"),
                Translations.of(
                        "The link may be old, or the experience it pointed to is no longer on sale. Everything else is still here.",
                        "Der Link ist vielleicht alt, oder das Erlebnis wird nicht mehr angeboten. Alles andere ist noch da.",
                        "Возможно, ссылка устарела или это впечатление больше не продаётся. Всё остальное на месте.",
                        "Il link potrebbe essere vecchio, o l'esperienza non è più in vendita. Tutto il resto è ancora qui.",
                        "De link is misschien oud, of de ervaring wordt niet meer verkocht. De rest staat er nog.",
                        "Link może być stary albo ta atrakcja nie jest już w sprzedaży. Reszta wciąż tu jest.",
                        "Можливо, посилання застаріле або це враження вже не продається. Усе інше на місці.",
                        "Puede que el enlace sea antiguo, o que la experiencia ya no esté a la venta. Todo lo demás sigue aquí.",
                        "Odkaz může být starý, nebo se zážitek už neprodává. Všechno ostatní je pořád tady.",
                        "Poate linkul e vechi, sau experiența nu mai este la vânzare. Restul este încă aici.",
                        "Lehet, hogy a link régi, vagy az élmény már nem kapható. Minden más továbbra is itt van.",
                        "Le lien est peut-être ancien, ou l'expérience n'est plus proposée. Tout le reste est toujours là."),
                new Link(Translations.of("Browse experiences", "Erlebnisse ansehen", "Смотреть впечатления",
                        "Scopri le esperienze", "Bekijk ervaringen", "Zobacz atrakcje", "Переглянути враження",
                        "Ver experiencias", "Prohlédnout zážitky", "Vezi experiențele", "Élmények böngészése",
                        "Voir les expériences"), "/excursions", false),
                new Link(Translations.of("Back home", "Zur Startseite", "На главную", "Torna alla home",
                        "Naar de homepage", "Strona główna", "На головну", "Volver al inicio", "Na úvodní stránku",
                        "Înapoi acasă", "Vissza a főoldalra", "Retour à l'accueil"), "/", false));
    }
}
