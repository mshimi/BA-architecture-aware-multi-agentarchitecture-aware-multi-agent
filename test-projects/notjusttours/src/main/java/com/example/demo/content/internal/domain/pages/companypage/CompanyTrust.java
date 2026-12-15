package com.example.demo.content.internal.domain.pages.companypage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The company-wide promises — the short trust chips, plus the one-line social-proof claim that sits under an auth
 * poster.
 *
 * <p>These were duplicated verbatim: the homepage hero shipped four badges (free cancellation, instant confirmation,
 * best-price promise, 24/7 support) and the auth poster shipped the same four plus "trusted local guides" — the same
 * strings, translated twice, in two files. Changing the promise meant remembering both.
 *
 * <p>Page-specific chips deliberately stay on their page: the transfers hero's "flight tracking & free wait time" is
 * a claim about transfers, not about the company, and does not belong here.
 *
 * <p>{@code socialProof} is separate from {@link CompanyStats#travellers()} on purpose — the stat is the bare figure
 * a stats band renders in a big number, this is a full sentence. Both quote the same count, so keep them consistent
 * when editing; folding them into one field would force every consumer to build the sentence itself.
 */
public record CompanyTrust(String key, boolean visible, List<Translated<String>> chips,
        Translated<String> socialProof) implements Section {

    /** The stable section key for the trust promises. */
    public static final String KEY = "trust";

    /** The most chips a page should pin — beyond this a trust row stops being scannable. */
    public static final int MAX_CHIPS = 8;

    public CompanyTrust {
        chips = chips == null ? List.of() : List.copyOf(chips);
        if (chips.size() > MAX_CHIPS) {
            throw new IllegalArgumentException(
                    "A trust row carries at most " + MAX_CHIPS + " chips, got " + chips.size());
        }
    }

    /** The built-in defaults — the five chips the auth poster shipped (the hero's four are the first four). */
    public static CompanyTrust defaults() {
        return new CompanyTrust(
                KEY,
                true,
                List.of(
                        Translations.of("Free cancellation", "Kostenlose Stornierung", "Бесплатная отмена",
                                "Cancellazione gratuita", "Gratis annuleren", "Bezpłatne anulowanie",
                                "Безкоштовне скасування", "Cancelación gratuita", "Zrušení zdarma", "Anulare gratuită",
                                "Ingyenes lemondás", "Annulation gratuite"),
                        Translations.of("Instant confirmation", "Sofortige Bestätigung", "Мгновенное подтверждение",
                                "Conferma immediata", "Directe bevestiging", "Natychmiastowe potwierdzenie",
                                "Миттєве підтвердження", "Confirmación instantánea", "Okamžité potvrzení",
                                "Confirmare instantanee", "Azonnali visszaigazolás", "Confirmation instantanée"),
                        Translations.of("Best-price promise", "Bestpreis-Garantie", "Гарантия лучшей цены",
                                "Garanzia del miglior prezzo", "Beste-prijsgarantie", "Gwarancja najlepszej ceny",
                                "Гарантія найкращої ціни", "Garantía del mejor precio", "Záruka nejlepší ceny",
                                "Garanția celui mai bun preț", "Legjobb ár garancia", "Garantie du meilleur prix"),
                        Translations.of("24/7 support", "Support rund um die Uhr", "Поддержка 24/7", "Assistenza 24/7",
                                "24/7 ondersteuning", "Wsparcie 24/7", "Підтримка 24/7", "Soporte 24/7",
                                "Podpora 24/7", "Asistență 24/7", "24/7 ügyfélszolgálat", "Assistance 24/7"),
                        Translations.of("Trusted local guides", "Vertrauenswürdige lokale Guides",
                                "Надёжные местные гиды", "Guide locali di fiducia", "Vertrouwde lokale gidsen",
                                "Zaufani lokalni przewodnicy", "Надійні місцеві гіди", "Guías locales de confianza",
                                "Důvěryhodní místní průvodci", "Ghizi locali de încredere",
                                "Megbízható helyi idegenvezetők", "Guides locaux de confiance")),
                // Was "Loved by 50,000+ travellers" — invented, for a company trading since 2026. Replaced with a
                // claim that is true on day one and that a customer can hold us to, rather than a number we cannot
                // support. Kept identical to AuthAside's line so the two surfaces cannot drift.
                Translations.of("Every excursion tested before we list it",
                        "Jeder Ausflug wird geprüft, bevor wir ihn anbieten",
                        "Каждая экскурсия проверена, прежде чем попасть в каталог",
                        "Ogni escursione è verificata prima di essere pubblicata",
                        "Elke excursie is getest voordat we hem aanbieden",
                        "Każda wycieczka sprawdzona, zanim trafi do oferty",
                        "Кожна екскурсія перевірена, перш ніж потрапити до каталогу",
                        "Cada excursión es verificada antes de publicarla",
                        "Každý výlet prověříme, než ho nabídneme",
                        "Fiecare excursie este verificată înainte de a fi listată",
                        "Minden kirándulást ellenőrzünk, mielőtt meghirdetjük",
                        "Chaque excursion est vérifiée avant d'être proposée"));
    }
}
