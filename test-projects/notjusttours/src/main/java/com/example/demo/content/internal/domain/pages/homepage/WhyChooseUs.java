package com.example.demo.content.internal.domain.pages.homepage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The home page <strong>why-choose-us</strong> section — section {@code eyebrow} / {@code heading} /
 * {@code subheading}, a list of {@link Feature}s (each a frontend {@code icon} key + copy) and a row of marketing
 * {@link Stat}s. Its stable {@link #key()} is {@code "whyChooseUs"}; the whole section toggles via {@code visible};
 * each feature / stat toggles independently and the lists are add / remove / reorder at runtime. {@link #defaults()}
 * ships the built-in content in every language.
 */
public record WhyChooseUs(String key, boolean visible, Translated<String> eyebrow, Translated<String> heading,
        Translated<String> subheading, List<Feature> features, List<Stat> stats) implements Section {

    /** The stable section key for the why-choose-us block. */
    public static final String KEY = "whyChooseUs";

    /**
     * One reason to choose us — independently hideable, with a frontend {@code icon} key (e.g. {@code "shield"}) and
     * translatable {@code title} / {@code body}.
     */
    public record Feature(boolean visible, String icon, Translated<String> title, Translated<String> body) {
    }

    /**
     * One marketing stat — independently hideable. {@code value} is language-neutral display text (e.g. {@code "50k+"},
     * {@code "4.9/5"}); {@code label} is translatable.
     */
    public record Stat(boolean visible, String value, Translated<String> label) {
    }

    /** The built-in default why-choose-us section — shown, four features, four stats, copy in every language. */
    public static WhyChooseUs defaults() {
        return new WhyChooseUs(
                KEY,
                true,
                Translations.of("Why choose us",
                        "Warum wir",
                        "Почему мы",
                        "Perché sceglierci",
                        "Waarom ons",
                        "Dlaczego my",
                        "Чому ми",
                        "Por qué elegirnos",
                        "Proč my",
                        "De ce noi",
                        "Miért mi",
                        "Pourquoi nous"),
                Translations.of("Travel with people who care",
                        "Reisen Sie mit Menschen, denen es wichtig ist",
                        "Путешествуйте с теми, кому не всё равно",
                        "Viaggia con chi ci tiene davvero",
                        "Reis met mensen die om je geven",
                        "Podróżuj z ludźmi, którym zależy",
                        "Подорожуйте з тими, кому не байдуже",
                        "Viaja con gente que se preocupa",
                        "Cestujte s lidmi, kterým na vás záleží",
                        "Călătorește cu oameni cărora le pasă",
                        "Utazz olyanokkal, akiknek fontos vagy",
                        "Voyagez avec des gens qui s'investissent"),
                Translations.of("We obsess over the details so you can focus on the experience.",
                        "Wir kümmern uns um die Details, damit Sie sich auf das Erlebnis konzentrieren können.",
                        "Мы продумываем каждую деталь, чтобы вы могли наслаждаться впечатлениями.",
                        "Ci occupiamo dei dettagli così tu puoi concentrarti sull'esperienza.",
                        "Wij letten op de details, zodat jij kunt genieten van de ervaring.",
                        "Dopracowujemy każdy szczegół, abyś mógł skupić się na przeżyciach.",
                        "Ми продумуємо кожну деталь, щоб ви могли зосередитися на враженнях.",
                        "Cuidamos cada detalle para que tú te centres en la experiencia.",
                        "Hlídáme detaily, abyste si mohli užít zážitek.",
                        "Ne ocupăm de detalii ca tu să te bucuri de experiență.",
                        "Mi a részletekre figyelünk, hogy te az élményre koncentrálhass.",
                        "Nous soignons les détails pour que vous profitiez de l'expérience."),
                List.of(
                        feature("hand",
                                Translations.of("Handpicked experiences", "Handverlesene Erlebnisse",
                                        "Тщательно отобранные впечатления", "Esperienze selezionate",
                                        "Zorgvuldig gekozen ervaringen", "Starannie wybrane atrakcje",
                                        "Ретельно відібрані враження", "Experiencias seleccionadas",
                                        "Pečlivě vybrané zážitky", "Experiențe atent selectate",
                                        "Gondosan válogatott élmények", "Des expériences triées sur le volet"),
                                Translations.of(
                                        "Every excursion is vetted by our team and trusted local partners.",
                                        "Jeder Ausflug wird von unserem Team und vertrauenswürdigen lokalen Partnern geprüft.",
                                        "Каждую экскурсию проверяет наша команда и надёжные местные партнёры.",
                                        "Ogni escursione è verificata dal nostro team e da partner locali fidati.",
                                        "Elke excursie wordt gecontroleerd door ons team en vertrouwde lokale partners.",
                                        "Każdą wycieczkę sprawdza nasz zespół i zaufani lokalni partnerzy.",
                                        "Кожну екскурсію перевіряє наша команда та надійні місцеві партнери.",
                                        "Cada excursión es verificada por nuestro equipo y socios locales de confianza.",
                                        "Každý výlet prověřuje náš tým a důvěryhodní místní partneři.",
                                        "Fiecare excursie este verificată de echipa noastră și de parteneri locali de încredere.",
                                        "Minden kirándulást ellenőriz csapatunk és megbízható helyi partnereink.",
                                        "Chaque excursion est vérifiée par notre équipe et des partenaires locaux de confiance.")),
                        feature("shield",
                                Translations.of("Secure & protected", "Sicher & geschützt", "Безопасно и надёжно",
                                        "Sicuro e protetto", "Veilig en beschermd", "Bezpiecznie i pewnie",
                                        "Безпечно й захищено", "Seguro y protegido", "Bezpečně a chráněně",
                                        "Sigur și protejat", "Biztonságos és védett", "Sécurisé et protégé"),
                                Translations.of("Safe payments and verified suppliers, every single time.",
                                        "Sichere Zahlungen und geprüfte Anbieter – jedes Mal.",
                                        "Безопасные платежи и проверенные поставщики — каждый раз.",
                                        "Pagamenti sicuri e fornitori verificati, ogni volta.",
                                        "Veilige betalingen en geverifieerde aanbieders, elke keer weer.",
                                        "Bezpieczne płatności i zweryfikowani dostawcy — za każdym razem.",
                                        "Безпечні платежі та перевірені постачальники — щоразу.",
                                        "Pagos seguros y proveedores verificados, siempre.",
                                        "Bezpečné platby a ověření dodavatelé, pokaždé.",
                                        "Plăți sigure și furnizori verificați, de fiecare dată.",
                                        "Biztonságos fizetés és ellenőrzött szolgáltatók, minden alkalommal.",
                                        "Paiements sécurisés et prestataires vérifiés, à chaque fois.")),
                        feature("refresh",
                                Translations.of("Flexible cancellation", "Flexible Stornierung", "Гибкая отмена",
                                        "Cancellazione flessibile", "Flexibel annuleren", "Elastyczna anulacja",
                                        "Гнучке скасування", "Cancelación flexible", "Flexibilní storno",
                                        "Anulare flexibilă", "Rugalmas lemondás", "Annulation flexible"),
                                Translations.of("Plans change — cancel free on most experiences up to 24h before.",
                                        "Pläne ändern sich – bei den meisten Erlebnissen bis 24 Stunden vorher kostenlos stornieren.",
                                        "Планы меняются — бесплатная отмена большинства впечатлений за 24 часа.",
                                        "I piani cambiano: cancella gratis la maggior parte delle esperienze fino a 24h prima.",
                                        "Plannen veranderen — annuleer de meeste ervaringen gratis tot 24u van tevoren.",
                                        "Plany się zmieniają — bezpłatne anulowanie większości atrakcji do 24h przed.",
                                        "Плани змінюються — безкоштовне скасування більшості вражень за 24 години.",
                                        "Los planes cambian: cancela gratis la mayoría de experiencias hasta 24h antes.",
                                        "Plány se mění — většinu zážitků zrušíte zdarma až 24 hodin předem.",
                                        "Planurile se schimbă — anulează gratuit majoritatea experiențelor cu 24h înainte.",
                                        "A tervek változnak — a legtöbb élmény ingyen lemondható 24 órával előtte.",
                                        "Les plans changent — annulation gratuite de la plupart des expériences jusqu'à 24h avant.")),
                        feature("chat",
                                Translations.of("24/7 human support", "Persönlicher Support rund um die Uhr",
                                        "Живая поддержка 24/7", "Assistenza umana 24/7",
                                        "24/7 menselijke ondersteuning", "Wsparcie ludzi 24/7", "Жива підтримка 24/7",
                                        "Soporte humano 24/7", "Lidská podpora 24/7", "Asistență umană 24/7",
                                        "Élő ügyfélszolgálat 24/7", "Assistance humaine 24/7"),
                                Translations.of("Real people on WhatsApp and chat whenever you need them.",
                                        "Echte Menschen auf WhatsApp und im Chat, wann immer Sie sie brauchen.",
                                        "Живые люди в WhatsApp и чате, когда бы вам ни понадобилось.",
                                        "Persone vere su WhatsApp e in chat, ogni volta che ti servono.",
                                        "Echte mensen op WhatsApp en chat, wanneer je ze nodig hebt.",
                                        "Prawdziwi ludzie na WhatsApp i czacie, kiedy tylko ich potrzebujesz.",
                                        "Справжні люди у WhatsApp і чаті, коли б вони не знадобилися.",
                                        "Personas reales en WhatsApp y chat siempre que las necesites.",
                                        "Skuteční lidé na WhatsAppu a chatu, kdykoli je potřebujete.",
                                        "Oameni reali pe WhatsApp și chat, ori de câte ori ai nevoie.",
                                        "Igazi emberek a WhatsAppon és chaten, amikor csak szükséged van rájuk.",
                                        "De vraies personnes sur WhatsApp et le chat, dès que vous en avez besoin."))),
                List.of(
                        stat("50k+", Translations.of("Happy travellers", "Zufriedene Reisende",
                                "Довольных путешественников", "Viaggiatori felici", "Blije reizigers",
                                "Zadowolonych podróżnych", "Задоволених мандрівників", "Viajeros felices",
                                "Spokojených cestovatelů", "Călători mulțumiți", "Elégedett utazó",
                                "Voyageurs satisfaits")),
                        stat("4.9/5", Translations.of("Average rating", "Durchschnittsbewertung", "Средняя оценка",
                                "Valutazione media", "Gemiddelde beoordeling", "Średnia ocena", "Середня оцінка",
                                "Valoración media", "Průměrné hodnocení", "Rating mediu", "Átlagos értékelés",
                                "Note moyenne")),
                        stat("300+", Translations.of("Experiences", "Erlebnisse", "Впечатлений", "Esperienze",
                                "Ervaringen", "Atrakcji", "Вражень", "Experiencias", "Zážitků", "Experiențe", "Élmény",
                                "Expériences")),
                        stat("24/7", Translations.of("Support", "Support", "Поддержка", "Assistenza", "Ondersteuning",
                                "Wsparcie", "Підтримка", "Soporte", "Podpora", "Asistență", "Ügyfélszolgálat",
                                "Assistance"))));
    }

    private static Feature feature(String icon, Translated<String> title, Translated<String> body) {
        return new Feature(true, icon, title, body);
    }

    /**
     * Builds a stat <strong>hidden</strong>. The shipped values — 50k travellers, 300+ experiences — are invented,
     * and the company began trading in 2026. Each {@link Stat} carries its own {@code visible} flag, so the
     * section keeps its features and heading and only the figures go quiet; an admin can switch one back on the
     * moment it is true.
     */
    private static Stat stat(String value, Translated<String> label) {
        return new Stat(false, value, label);
    }
}
