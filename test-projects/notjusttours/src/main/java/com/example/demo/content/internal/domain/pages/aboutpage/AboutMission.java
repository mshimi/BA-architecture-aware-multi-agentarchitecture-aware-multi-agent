package com.example.demo.content.internal.domain.pages.aboutpage;

import com.example.demo.content.internal.domain.pages.Image;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The About page <strong>mission</strong> split — {@code eyebrow} / {@code heading}, a lead + support paragraph, a
 * list of translated {@code points}, and a photo badge ({@code badgeValue} language-neutral, e.g. {@code "Est. 2026"},
 * plus a translated {@code badgeCaption}). {@code image} is a nullable {@link Image} (null → the gradient placeholder).
 * Stable {@link #key()} is {@code "aboutMission"}; {@link #defaults()} ships the copy in every language.
 */
public record AboutMission(String key, boolean visible, Image image, Translated<String> eyebrow,
        Translated<String> heading, Translated<String> bodyLead, Translated<String> bodySupport,
        List<Translated<String>> points, String badgeValue, Translated<String> badgeCaption) implements Section {

    /** The stable section key for the about mission split. */
    public static final String KEY = "aboutMission";

    /** The built-in default about mission — shown, no photo yet, copy in every language. */
    public static AboutMission defaults() {
        return new AboutMission(
                KEY,
                true,
                null,
                Translations.of("Who we are",
                        "Wer wir sind",
                        "Кто мы",
                        "Chi siamo",
                        "Wie we zijn",
                        "Kim jesteśmy",
                        "Хто ми",
                        "Quiénes somos",
                        "Kdo jsme",
                        "Cine suntem",
                        "Kik vagyunk",
                        "Qui nous sommes"),
                Translations.of("More than a booking site — your local crew",
                        "Mehr als eine Buchungsseite – dein lokales Team",
                        "Больше, чем сайт бронирования — ваша местная команда",
                        "Più di un sito di prenotazioni — la tua squadra locale",
                        "Meer dan een boekingssite — je lokale crew",
                        "Więcej niż strona rezerwacji — Twoja lokalna ekipa",
                        "Більше, ніж сайт бронювання — ваша місцева команда",
                        "Más que una web de reservas: tu equipo local",
                        "Víc než rezervační web — vaše místní parta",
                        "Mai mult decât un site de rezervări — echipa ta locală",
                        "Több mint egy foglalási oldal — a helyi csapatod",
                        "Plus qu'un site de réservation — votre équipe locale"),
                Translations.of(
                        "What started as two dive guides in Hurghada answering “what should we do today?” has grown into a full team of locals, guides and travel obsessives. We built not just tours because travellers deserved a simpler, more honest way to discover the Red Sea.",
                        "Was als zwei Tauchguides in Hurghada begann, die die Frage „Was sollen wir heute machen?“ beantworteten, ist zu einem ganzen Team aus Einheimischen, Guides und Reisebegeisterten gewachsen. Wir haben not just tours gegründet, weil Reisende einen einfacheren, ehrlicheren Weg verdient haben, das Rote Meer zu entdecken.",
                        "То, что началось с двух дайв-гидов в Хургаде, отвечавших на вопрос «чем сегодня заняться?», выросло в целую команду местных жителей, гидов и увлечённых путешественников. Мы создали not just tours, потому что путешественники заслуживают более простого и честного способа открыть для себя Красное море.",
                        "Quello che è iniziato con due guide sub a Hurghada che rispondevano alla domanda “cosa facciamo oggi?” è diventato un intero team di local, guide e appassionati di viaggi. Abbiamo creato not just tours perché i viaggiatori meritavano un modo più semplice e onesto di scoprire il Mar Rosso.",
                        "Wat begon als twee duikgidsen in Hurghada die de vraag “wat zullen we vandaag doen?” beantwoordden, is uitgegroeid tot een heel team van locals, gidsen en reisfanaten. We bouwden not just tours omdat reizigers een eenvoudigere, eerlijkere manier verdienden om de Rode Zee te ontdekken.",
                        "To, co zaczęło się od dwóch instruktorów nurkowania w Hurghadzie odpowiadających na pytanie „co dziś robimy?”, przerodziło się w cały zespół mieszkańców, przewodników i pasjonatów podróży. Stworzyliśmy not just tours, bo podróżni zasługiwali na prostszy i bardziej uczciwy sposób odkrywania Morza Czerwonego.",
                        "Те, що почалося з двох дайв-гідів у Хургаді, які відповідали на запитання «чим сьогодні зайнятися?», переросло в цілу команду місцевих, гідів і затятих мандрівників. Ми створили not just tours, бо мандрівники заслуговують на простіший і чесніший спосіб відкрити Червоне море.",
                        "Lo que empezó como dos guías de buceo en Hurghada respondiendo a “¿qué hacemos hoy?” se ha convertido en todo un equipo de locales, guías y apasionados de los viajes. Creamos not just tours porque los viajeros merecían una forma más sencilla y honesta de descubrir el Mar Rojo.",
                        "To, co začalo jako dva potápěčští průvodci v Hurghadě odpovídající na otázku „co dnes budeme dělat?“, vyrostlo v celý tým místních, průvodců a cestovatelských nadšenců. Vytvořili jsme not just tours, protože cestovatelé si zasloužili jednodušší a poctivější způsob, jak objevovat Rudé moře.",
                        "Ceea ce a început cu doi ghizi de scufundări din Hurghada care răspundeau la întrebarea „ce facem azi?” a devenit o întreagă echipă de localnici, ghizi și pasionați de călătorii. Am creat not just tours pentru că turiștii meritau un mod mai simplu și mai onest de a descoperi Marea Roșie.",
                        "Ami két hurghadai búvároktatóval kezdődött, akik a „mit csináljunk ma?” kérdésre válaszoltak, mára helyiek, idegenvezetők és utazásmániások egész csapatává nőtte ki magát. Azért hoztuk létre a not just tourst, mert az utazók egyszerűbb, őszintébb módot érdemeltek a Vörös-tenger felfedezésére.",
                        "Ce qui a commencé avec deux guides de plongée à Hurghada répondant à la question « qu'est-ce qu'on fait aujourd'hui ? » est devenu toute une équipe de locaux, de guides et de passionnés de voyage. Nous avons créé not just tours parce que les voyageurs méritaient une façon plus simple et plus honnête de découvrir la mer Rouge."),
                Translations.of(
                        "Every experience on our platform is one we'd send our own friends on — vetted in person, priced fairly, and backed by people who pick up the phone.",
                        "Jedes Erlebnis auf unserer Plattform ist eines, auf das wir auch unsere eigenen Freunde schicken würden – persönlich geprüft, fair bepreist und von Menschen begleitet, die ans Telefon gehen.",
                        "Каждое впечатление на нашей платформе — то, на которое мы отправили бы собственных друзей: лично проверенное, с честной ценой и с поддержкой людей, которые отвечают на звонки.",
                        "Ogni esperienza sulla nostra piattaforma è una su cui manderemmo i nostri stessi amici — verificata di persona, con un prezzo giusto e supportata da persone che rispondono al telefono.",
                        "Elke ervaring op ons platform is er een waar we onze eigen vrienden naartoe zouden sturen — persoonlijk gecontroleerd, eerlijk geprijsd en gesteund door mensen die de telefoon opnemen.",
                        "Każda atrakcja na naszej platformie to taka, na którą wysłalibyśmy własnych znajomych — sprawdzona osobiście, uczciwie wyceniona i wspierana przez ludzi, którzy odbierają telefon.",
                        "Кожне враження на нашій платформі — це те, на яке ми відправили б власних друзів: перевірене особисто, з чесною ціною та підтримкою людей, які відповідають на дзвінки.",
                        "Cada experiencia de nuestra plataforma es una a la que enviaríamos a nuestros propios amigos: verificada en persona, con un precio justo y respaldada por personas que contestan el teléfono.",
                        "Každý zážitek na naší platformě je takový, na který bychom poslali vlastní přátele — osobně prověřený, férově naceněný a podpořený lidmi, kteří zvednou telefon.",
                        "Fiecare experiență de pe platforma noastră este una la care ne-am trimite proprii prieteni — verificată personal, cu un preț corect și susținută de oameni care răspund la telefon.",
                        "Platformunk minden élményét a saját barátainknak is ajánlanánk — személyesen ellenőrizve, méltányos áron, és olyan emberekkel a háttérben, akik felveszik a telefont.",
                        "Chaque expérience sur notre plateforme est une expérience à laquelle nous enverrions nos propres amis — vérifiée en personne, à un prix juste, et soutenue par des gens qui décrochent le téléphone."),
                List.of(
                        Translations.of("Every experience is vetted in person by our own team.",
                                "Jedes Erlebnis wird von unserem eigenen Team persönlich geprüft.",
                                "Каждое впечатление лично проверяет наша команда.",
                                "Ogni esperienza è verificata di persona dal nostro team.",
                                "Elke ervaring wordt persoonlijk gecontroleerd door ons eigen team.",
                                "Każda atrakcja jest osobiście sprawdzana przez nasz zespół.",
                                "Кожне враження особисто перевіряє наша команда.",
                                "Cada experiencia es verificada en persona por nuestro equipo.",
                                "Každý zážitek osobně prověřuje náš tým.",
                                "Fiecare experiență este verificată personal de echipa noastră.",
                                "Minden élményt személyesen ellenőriz a csapatunk.",
                                "Chaque expérience est vérifiée en personne par notre équipe."),
                        Translations.of("Fair, transparent pricing — no hidden fees, ever.",
                                "Faire, transparente Preise – niemals versteckte Gebühren.",
                                "Честные, прозрачные цены — никаких скрытых платежей.",
                                "Prezzi equi e trasparenti — mai costi nascosti.",
                                "Eerlijke, transparante prijzen — nooit verborgen kosten.",
                                "Uczciwe, przejrzyste ceny — nigdy żadnych ukrytych opłat.",
                                "Чесні, прозорі ціни — жодних прихованих платежів.",
                                "Precios justos y transparentes: nunca cargos ocultos.",
                                "Férové a transparentní ceny — nikdy žádné skryté poplatky.",
                                "Prețuri corecte și transparente — niciodată taxe ascunse.",
                                "Tisztességes, átlátható árak — soha semmi rejtett díj.",
                                "Des prix justes et transparents — jamais de frais cachés."),
                        Translations.of("Real humans who pick up the phone when you need them.",
                                "Echte Menschen, die ans Telefon gehen, wenn du sie brauchst.",
                                "Настоящие люди, которые отвечают на звонок, когда они вам нужны.",
                                "Persone vere che rispondono al telefono quando ne hai bisogno.",
                                "Echte mensen die de telefoon opnemen wanneer je ze nodig hebt.",
                                "Prawdziwi ludzie, którzy odbierają telefon, gdy ich potrzebujesz.",
                                "Справжні люди, які відповідають на дзвінок, коли вони вам потрібні.",
                                "Personas reales que contestan el teléfono cuando las necesitas.",
                                "Skuteční lidé, kteří zvednou telefon, když je potřebujete.",
                                "Oameni reali care răspund la telefon când ai nevoie de ei.",
                                "Igazi emberek, akik felveszik a telefont, amikor szükséged van rájuk.",
                                "De vraies personnes qui décrochent quand vous en avez besoin.")),
                "Est. 2026",
                Translations.of("Hurghada, Egypt",
                        "Hurghada, Ägypten",
                        "Хургада, Египет",
                        "Hurghada, Egitto",
                        "Hurghada, Egypte",
                        "Hurghada, Egipt",
                        "Хургада, Єгипет",
                        "Hurghada, Egipto",
                        "Hurghada, Egypt",
                        "Hurghada, Egipt",
                        "Hurghada, Egyiptom",
                        "Hurghada, Égypte"));
    }
}
