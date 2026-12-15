package com.example.demo.content.internal.domain.pages.contactpage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The "when we're on" card — a caption/value list covering support hours and on-the-day cover. Stable
 * {@link #key()} is {@code "contactHours"}; each row hides independently.
 *
 * <p>A row's {@code value} is the restricted markdown the legal clauses use, so a row can print a company fact
 * rather than repeat it: the support row is just {@code {openingHours}}. Rows are a list rather than fixed fields
 * because what a company is reachable for changes — a seasonal out-of-hours number, an office once there is one —
 * and that should not need a deploy.
 *
 * <p>There were three rows. The third printed a street address under "Büro" and is gone; see {@link #defaults()}.
 */
public record ContactHours(String key, boolean visible, Translated<String> heading, List<Row> rows)
        implements Section {

    /** The stable section key for the hours card. */
    public static final String KEY = "contactHours";

    public ContactHours {
        rows = rows == null ? List.of() : List.copyOf(rows);
    }

    /** One caption/value line. {@code value} may carry {@code {companyField}} placeholders and line breaks. */
    public record Row(boolean visible, Translated<String> label, Translated<String> value) {
    }

    /**
     * The built-in default hours card — two rows now, not three.
     *
     * <p><strong>The office row is gone.</strong> It printed a street address under the heading "Büro", and that
     * address was invented. The real one is the founder's home, which is deliberately not published — so there is
     * no office to name, and a fabricated one is worse than none. The imprint carries the serviceable address the
     * law requires; a contact card does not need to repeat it as though staff sat there.
     *
     * <p><strong>The 24/7 row survives, with an honest object.</strong> It used to promise "your driver's number is
     * on your voucher" — the voucher carries no driver number, so that was a claim about a document we generate
     * which that document did not keep. The cover itself is real: the same number that answers support during
     * business hours is the emergency line around the clock for guests already travelling. So the row now points at
     * the emergency contact, which the voucher does print.
     */
    public static ContactHours defaults() {
        return new ContactHours(
                KEY,
                true,
                Translations.of("When we're on", "Wann wir da sind", "Когда мы на связи", "Quando siamo attivi",
                        "Wanneer we er zijn", "Kiedy jesteśmy dostępni", "Коли ми на зв'язку", "Cuándo estamos",
                        "Kdy jsme tu", "Când suntem disponibili", "Mikor vagyunk elérhetők", "Quand nous sommes là"),
                List.of(
                        new Row(true,
                                Translations.of("Support", "Support", "Поддержка", "Assistenza", "Support",
                                        "Wsparcie", "Підтримка", "Soporte", "Podpora", "Suport", "Ügyfélszolgálat",
                                        "Assistance"),
                                Translations.same("{openingHours}")),   // pure token — the value is interpolated per language
                        new Row(true,
                                Translations.of("On the day", "Am Reisetag", "В день поездки", "Il giorno stesso",
                                        "Op de dag zelf", "W dniu wyjazdu", "У день поїздки", "El mismo día",
                                        "V den cesty", "În ziua respectivă", "Az utazás napján", "Le jour même"),
                                Translations.of(
                                        "24/7 for guests already travelling — the emergency number is on your "
                                                + "voucher",
                                        "24/7 für Gäste, die bereits unterwegs sind — die Notfallnummer steht auf "
                                                + "Ihrem Voucher",
                                        "24/7 для гостей, уже находящихся в поездке — номер для экстренной связи "
                                                + "указан в ваучере",
                                        "24/7 per gli ospiti già in viaggio — il numero di emergenza è sul voucher",
                                        "24/7 voor gasten die al op reis zijn — het noodnummer staat op je voucher",
                                        "24/7 dla gości już w podróży — numer alarmowy jest na voucherze",
                                        "24/7 для гостей, які вже в подорожі — номер для екстреного зв'язку "
                                                + "вказаний у ваучері",
                                        "24/7 para huéspedes que ya están de viaje — el número de emergencia está "
                                                + "en tu bono",
                                        "24/7 pro hosty již na cestě — číslo pro naléhavé případy najdete na "
                                                + "voucheru",
                                        "24/7 pentru oaspeții deja plecați — numărul de urgență este pe voucher",
                                        "0–24 a már úton lévő vendégeknek — a segélyhívó szám a voucheren található",
                                        "24/7 pour les clients déjà en voyage — le numéro d'urgence figure sur "
                                                + "votre bon"))));
    }
}
