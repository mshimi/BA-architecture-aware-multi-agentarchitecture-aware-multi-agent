package com.example.demo.content.internal.domain.pages.excursionspage;

import com.example.demo.content.internal.domain.pages.Image;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * The excursions page <strong>hero</strong> — the navy headline banner at the top of {@code /excursions}. Same shape as
 * the home page {@code Hero} but without the trust-badge highlights (this banner carries none): a stable {@link #key()}
 * of {@code "hero"}, a {@code visible} toggle, a reusable {@link Image} {@code background}, and the {@code eyebrow} /
 * {@code headline} / {@code subheadline} copy {@link Translated} across every storefront language. {@link #defaults()}
 * is the built-in content; an admin edit overrides it.
 *
 * <p>The search bar, destination chips and date picker that sit inside this banner on the storefront are functional /
 * data-driven and stay in the frontend — only this copy is CMS-editable.
 */
public record ExcursionsHero(String key, boolean visible, Image background, Translated<String> eyebrow,
        Translated<String> headline, Translated<String> subheadline) implements Section {

    /** The stable section key for the excursions hero. */
    public static final String KEY = "hero";

    /** The built-in default hero — shown, no background image yet, copy in every language. */
    public static ExcursionsHero defaults() {
        return new ExcursionsHero(
                KEY,
                true,
                null, // no background image until an admin picks one (navy gradient until then)
                Translations.of("Explore experiences",
                        "Erlebnisse entdecken",
                        "Откройте для себя впечатления",
                        "Esplora le esperienze",
                        "Ontdek ervaringen",
                        "Odkryj wrażenia",
                        "Відкрийте враження",
                        "Explora experiencias",
                        "Objevte zážitky",
                        "Descoperă experiențe",
                        "Fedezz fel élményeket",
                        "Explorez les expériences"),
                Translations.of("Your next adventure starts here",
                        "Ihr nächstes Abenteuer beginnt hier",
                        "Ваше следующее приключение начинается здесь",
                        "La tua prossima avventura inizia qui",
                        "Jouw volgende avontuur begint hier",
                        "Twoja następna przygoda zaczyna się tutaj",
                        "Ваша наступна пригода починається тут",
                        "Tu próxima aventura comienza aquí",
                        "Vaše další dobrodružství začíná zde",
                        "Următoarea ta aventură începe aici",
                        "A következő kalandod itt kezdődik",
                        "Votre prochaine aventure commence ici"),
                Translations.of(
                        "Handpicked tours and day trips with trusted local guides — unforgettable moments, wherever you're headed.",
                        "Handverlesene Touren und Tagesausflüge mit vertrauenswürdigen lokalen Guides – unvergessliche Momente, wohin Sie auch reisen.",
                        "Тщательно отобранные туры и однодневные поездки с надёжными местными гидами — незабываемые моменты, куда бы вы ни направлялись.",
                        "Tour ed escursioni giornaliere selezionati con guide locali di fiducia — momenti indimenticabili, ovunque tu vada.",
                        "Zorgvuldig geselecteerde tours en dagtrips met vertrouwde lokale gidsen — onvergetelijke momenten, waar je ook heen gaat.",
                        "Starannie wybrane wycieczki i jednodniowe wyprawy z zaufanymi lokalnymi przewodnikami — niezapomniane chwile, dokądkolwiek się wybierasz.",
                        "Ретельно відібрані тури та одноденні поїздки з надійними місцевими гідами — незабутні миті, куди б ви не прямували.",
                        "Tours y excursiones de un día seleccionados con guías locales de confianza: momentos inolvidables, vayas donde vayas.",
                        "Pečlivě vybrané výlety a jednodenní exkurze s důvěryhodnými místními průvodci — nezapomenutelné okamžiky, ať už míříte kamkoli.",
                        "Tururi și excursii de o zi atent selectate, cu ghizi locali de încredere — momente de neuitat, oriunde ai merge.",
                        "Gondosan válogatott túrák és egynapos kirándulások megbízható helyi idegenvezetőkkel — felejthetetlen pillanatok, bárhová is tartasz.",
                        "Des excursions et sorties à la journée triées sur le volet avec des guides locaux de confiance — des moments inoubliables, où que vous alliez."));
    }
}
