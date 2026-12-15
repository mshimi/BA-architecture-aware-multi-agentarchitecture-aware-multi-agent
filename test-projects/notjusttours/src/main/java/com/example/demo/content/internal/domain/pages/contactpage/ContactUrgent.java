package com.example.demo.content.internal.domain.pages.contactpage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * The dark card at the bottom of the contact sidebar — the nudge that sends a guest travelling within 48 hours to
 * the channel the team actually watches. Stable {@link #key()} is {@code "contactUrgent"}.
 */
public record ContactUrgent(String key, boolean visible, Translated<String> heading, Translated<String> body)
        implements Section {

    /** The stable section key for the urgent-travel card. */
    public static final String KEY = "contactUrgent";

    /** The built-in default urgent card — shown, carrying the copy the storefront shipped with. */
    public static ContactUrgent defaults() {
        return new ContactUrgent(
                KEY,
                true,
                Translations.of("Travelling in the next 48 hours?", "Reist du in den nächsten 48 Stunden?",
                        "Отправляетесь в ближайшие 48 часов?", "Parti nelle prossime 48 ore?",
                        "Reis je binnen 48 uur?", "Wyjeżdżasz w ciągu 48 godzin?",
                        "Вирушаєте протягом 48 годин?", "¿Viajas en las próximas 48 horas?",
                        "Cestujete v příštích 48 hodinách?", "Călătorești în următoarele 48 de ore?",
                        "A következő 48 órában utazol?", "Vous partez dans les 48 heures ?"),
                // "the team on the ground" was invented — there is no team and nobody on the ground. WhatsApp being
                // the closest-watched channel is true and stays. Also promoted out of englishOnly, which was
                // leaving this paragraph in English on every non-English page.
                Translations.of(
                        "Message us on WhatsApp instead of email — it's the channel we watch most closely, and it "
                                + "reaches us fastest.",
                        "Schreib uns auf WhatsApp statt per E-Mail — diesen Kanal beobachten wir am genauesten, "
                                + "und er erreicht uns am schnellsten.",
                        "Напишите нам в WhatsApp вместо электронной почты — этот канал мы отслеживаем внимательнее "
                                + "всего, и через него до нас можно добраться быстрее всего.",
                        "Scrivici su WhatsApp invece che per email — è il canale che seguiamo più da vicino e "
                                + "quello che ci raggiunge più in fretta.",
                        "Stuur ons een bericht op WhatsApp in plaats van e-mail — dat kanaal houden we het scherpst "
                                + "in de gaten en het bereikt ons het snelst.",
                        "Napisz do nas na WhatsAppie zamiast e-mailem — ten kanał sprawdzamy najczęściej i "
                                + "najszybciej do nas dotrze.",
                        "Напишіть нам у WhatsApp замість електронної пошти — цей канал ми відстежуємо найуважніше, "
                                + "і він доходить до нас найшвидше.",
                        "Escríbenos por WhatsApp en lugar de por correo — es el canal que vigilamos más de cerca y "
                                + "el que nos llega antes.",
                        "Napište nám na WhatsApp místo e-mailu — tento kanál sledujeme nejpozorněji a dostane se "
                                + "k nám nejrychleji.",
                        "Scrie-ne pe WhatsApp în loc de e-mail — este canalul pe care îl urmărim cel mai atent și "
                                + "ajunge la noi cel mai repede.",
                        "Írj nekünk WhatsAppon e-mail helyett — ezt a csatornát figyeljük a legjobban, és így érsz "
                                + "el minket a leggyorsabban.",
                        "Écrivez-nous sur WhatsApp plutôt que par e-mail — c'est le canal que nous surveillons de "
                                + "plus près et celui qui nous atteint le plus vite."));
    }
}
