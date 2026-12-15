package com.example.demo.content.internal.domain.pages.contactpage;

import com.example.demo.content.internal.domain.pages.Link;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * The "try the help centre first" card in the contact sidebar — the deflection that saves a visitor the wait and the
 * team the ticket. Stable {@link #key()} is {@code "contactHelp"}.
 */
public record ContactHelp(String key, boolean visible, Translated<String> heading, Translated<String> body, Link cta)
        implements Section {

    /** The stable section key for the help-centre card. */
    public static final String KEY = "contactHelp";

    /** The built-in default help-centre card — shown, carrying the copy the storefront shipped with. */
    public static ContactHelp defaults() {
        return new ContactHelp(
                KEY,
                true,
                Translations.of("Try the help centre first", "Schau zuerst ins Hilfe-Center",
                        "Сначала загляните в справочный центр", "Prova prima il centro assistenza",
                        "Kijk eerst in het helpcentrum", "Najpierw zajrzyj do centrum pomocy",
                        "Спершу загляньте до довідкового центру", "Prueba primero el centro de ayuda",
                        "Zkuste nejdřív centrum nápovědy", "Încearcă mai întâi centrul de ajutor",
                        "Nézd meg előbb a súgóközpontot", "Consultez d'abord le centre d'aide"),
                Translations.of(
                        "Cancellations, payment, how airport pickups work — the most common questions are already "
                                + "answered, and you won't have to wait for a reply.",
                        "Stornierungen, Zahlung, wie die Flughafenabholung funktioniert — die häufigsten Fragen "
                                + "sind schon beantwortet, und du musst nicht auf eine Antwort warten.",
                        "Отмены, оплата, как работает встреча в аэропорту — на самые частые вопросы уже есть "
                                + "ответы, и ждать не придётся.",
                        "Cancellazioni, pagamento, come funziona il transfer dall'aeroporto — alle domande più "
                                + "frequenti abbiamo già risposto, senza attese.",
                        "Annuleringen, betaling, hoe ophalen op het vliegveld werkt — de meestgestelde vragen zijn "
                                + "al beantwoord, dus je hoeft niet te wachten.",
                        "Anulacje, płatność, jak działa odbiór z lotniska — na najczęstsze pytania już "
                                + "odpowiedzieliśmy, więc nie musisz czekać.",
                        "Скасування, оплата, як працює зустріч в аеропорту — на найчастіші питання вже є "
                                + "відповіді, і чекати не доведеться.",
                        "Cancelaciones, pago, cómo funcionan las recogidas en el aeropuerto: las preguntas más "
                                + "frecuentes ya están respondidas y no tendrás que esperar.",
                        "Zrušení, platba, jak funguje vyzvednutí na letišti — na nejčastější otázky už jsme "
                                + "odpověděli a nemusíte čekat.",
                        "Anulări, plată, cum funcționează preluarea de la aeroport — cele mai frecvente întrebări "
                                + "au deja răspuns, fără să aștepți.",
                        "Lemondás, fizetés, hogyan működik a repülőtéri felvétel — a leggyakoribb kérdésekre már "
                                + "megvan a válasz, nem kell várnod.",
                        "Annulations, paiement, comment fonctionne la prise en charge à l'aéroport — les questions "
                                + "les plus fréquentes ont déjà leur réponse, sans attendre."),
                new Link(Translations.of("Browse the help centre", "Zum Hilfe-Center", "Открыть справочный центр",
                        "Vai al centro assistenza", "Naar het helpcentrum", "Przejdź do centrum pomocy",
                        "Відкрити довідковий центр", "Ir al centro de ayuda", "Otevřít centrum nápovědy",
                        "Vezi centrul de ajutor", "Súgóközpont megnyitása", "Parcourir le centre d'aide"),
                        "/faq", false));
    }
}
