package com.example.demo.content.internal.domain.pages.aboutpage;

import com.example.demo.content.internal.domain.pages.Link;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * The About page closing <strong>CTA</strong> — a {@code heading} / {@code subheading} and two call-to-action
 * {@link Link}s. Stable {@link #key()} is {@code "aboutCta"}; {@link #defaults()} ships the copy in every language.
 */
public record AboutCta(String key, boolean visible, Translated<String> heading, Translated<String> subheading,
        Link primaryCta, Link secondaryCta) implements Section {

    /** The stable section key for the about closing CTA. */
    public static final String KEY = "aboutCta";

    /** The built-in default about CTA — shown, copy in every language. */
    public static AboutCta defaults() {
        return new AboutCta(
                KEY,
                true,
                Translations.of("Ready to travel with people who care?",
                        "Bereit, mit Menschen zu reisen, denen es wichtig ist?",
                        "Готовы путешествовать с теми, кому не всё равно?", "Pronto a viaggiare con persone a cui importa?",
                        "Klaar om te reizen met mensen die om je geven?", "Gotowy podróżować z ludźmi, którym zależy?",
                        "Готові подорожувати з тими, кому не байдуже?", "¿Listo para viajar con gente que se preocupa?",
                        "Připraveni cestovat s lidmi, kterým na vás záleží?", "Gata să călătorești cu oameni cărora le pasă?",
                        "Készen állsz olyanokkal utazni, akiknek fontos vagy?",
                        "Prêt à voyager avec des gens qui s'investissent ?"),
                Translations.of("Browse handpicked experiences and let our local team handle the rest.",
                        "Stöbere durch handverlesene Erlebnisse und überlasse den Rest unserem lokalen Team.",
                        "Выбирайте из тщательно отобранных впечатлений, а остальное доверьте нашей местной команде.",
                        "Sfoglia esperienze selezionate e lascia il resto al nostro team locale.",
                        "Blader door zorgvuldig gekozen ervaringen en laat de rest aan ons lokale team over.",
                        "Przeglądaj starannie wybrane atrakcje, a resztą zajmie się nasz lokalny zespół.",
                        "Обирайте з ретельно відібраних вражень, а решту довірте нашій місцевій команді.",
                        "Explora experiencias seleccionadas y deja el resto en manos de nuestro equipo local.",
                        "Procházejte pečlivě vybrané zážitky a zbytek nechte na našem místním týmu.",
                        "Răsfoiește experiențe atent alese și lasă restul pe seama echipei noastre locale.",
                        "Böngéssz a gondosan válogatott élmények között, a többit bízd a helyi csapatunkra.",
                        "Parcourez des expériences triées sur le volet et laissez notre équipe locale s'occuper du reste."),
                new Link(Translations.of("Explore experiences", "Erlebnisse entdecken", "Смотреть впечатления",
                        "Scopri le esperienze", "Ontdek ervaringen", "Odkryj atrakcje", "Переглянути враження",
                        "Descubre experiencias", "Prozkoumat zážitky", "Descoperă experiențele",
                        "Élmények felfedezése", "Découvrir les expériences"), "/excursions", false),
                new Link(Translations.of("Talk to us", "Sprich mit uns", "Свяжитесь с нами", "Parla con noi",
                        "Praat met ons", "Porozmawiaj z nami", "Поговоріть з нами", "Habla con nosotros", "Napište nám",
                        "Vorbește cu noi", "Beszélj velünk", "Parlez-nous"), "/contact", false));
    }
}
