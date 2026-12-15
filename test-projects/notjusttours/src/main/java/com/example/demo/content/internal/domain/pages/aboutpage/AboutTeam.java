package com.example.demo.content.internal.domain.pages.aboutpage;

import com.example.demo.content.internal.domain.pages.Image;
import com.example.demo.content.internal.domain.pages.Link;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The About page <strong>team</strong> — {@code eyebrow} / {@code heading} / {@code subheading}, a call-to-action
 * {@link Link}, and a list of {@link Member}s (each a language-neutral {@code name}, translatable {@code role} /
 * {@code bio}, and an optional avatar {@link Image} → initials + gradient placeholder). Stable {@link #key()} is
 * {@code "aboutTeam"}; {@link #defaults()} ships the copy in every language.
 */
public record AboutTeam(String key, boolean visible, Translated<String> eyebrow, Translated<String> heading,
        Translated<String> subheading, Link cta, List<Member> members) implements Section {

    /** The stable section key for the about team. */
    public static final String KEY = "aboutTeam";

    /** One team member — independently hideable; {@code name} is language-neutral; {@code image} is nullable. */
    public record Member(boolean visible, String name, Translated<String> role, Translated<String> bio, Image image) {
    }

    /** The built-in default about team — shown, four members (no photos yet), copy in every language. */
    /**
     * Ships <strong>hidden</strong>, and this is the most important of the hidden sections.
     *
     * <p>The four members below are invented: {@code Nour A.}, {@code Karim H.} and {@code Sara M.} do not exist,
     * and {@code Mahmoud S.} is a real person given a role he does not hold ("lead guide", "diver, storyteller").
     * A wrong statistic is embarrassing; a <strong>named colleague with a fabricated job title and biography</strong>
     * is a different category — either it misrepresents a real individual, or it invents an employee a customer may
     * ask to speak to. The "We're hiring" link goes with it.
     *
     * <p>The company is one person, who has asked that his background stay off the site. So this section does not
     * get trimmed to a single accurate profile — it stays dark. The page carries what the company promises instead
     * of who it introduces, which is the honest shape for a business on its first week.
     */
    public static AboutTeam defaults() {
        return new AboutTeam(
                KEY,
                false,
                Translations.of("The people", "Die Menschen", "Люди", "Le persone", "De mensen", "Ludzie", "Люди",
                        "Las personas", "Lidé", "Oamenii", "Az emberek", "Les gens"),
                Translations.of("Meet your local crew", "Lerne dein lokales Team kennen",
                        "Познакомьтесь с вашей местной командой", "Conosci la tua squadra locale",
                        "Ontmoet je lokale crew", "Poznaj swoją lokalną ekipę",
                        "Знайомтеся з вашою місцевою командою", "Conoce a tu equipo local",
                        "Poznejte svou místní partu", "Cunoaște-ți echipa locală", "Ismerd meg a helyi csapatod",
                        "Rencontrez votre équipe locale"),
                Translations.of("Guides, planners and problem-solvers who live and breathe the Red Sea.",
                        "Guides, Planer und Problemlöser, die das Rote Meer leben und atmen.",
                        "Гиды, организаторы и решатели проблем, которые живут Красным морем.",
                        "Guide, organizzatori e risolutori di problemi che vivono e respirano il Mar Rosso.",
                        "Gidsen, planners en probleemoplossers die de Rode Zee leven en ademen.",
                        "Przewodnicy, planiści i rozwiązywacze problemów, którzy żyją Morzem Czerwonym.",
                        "Гіди, організатори та розв'язувачі проблем, які живуть Червоним морем.",
                        "Guías, planificadores y solucionadores que viven y respiran el Mar Rojo.",
                        "Průvodci, plánovači a řešitelé problémů, kteří žijí a dýchají Rudým mořem.",
                        "Ghizi, planificatori și rezolvatori de probleme care trăiesc și respiră Marea Roșie.",
                        "Idegenvezetők, tervezők és problémamegoldók, akik a Vörös-tengert élik és lélegzik.",
                        "Guides, planificateurs et solutionneurs qui vivent et respirent la mer Rouge."),
                new Link(Translations.of("We're hiring", "Wir stellen ein", "Мы нанимаем", "Stiamo assumendo",
                        "We nemen aan", "Rekrutujemy", "Ми наймаємо", "Estamos contratando", "Nabíráme", "Angajăm",
                        "Toborzunk", "Nous recrutons"), "/contact", false),
                List.of(
                        member("Mahmoud S.",
                                Translations.of("Founder & lead guide", "Gründer & leitender Guide",
                                        "Основатель и главный гид", "Fondatore e guida principale",
                                        "Oprichter & hoofdgids", "Założyciel i główny przewodnik",
                                        "Засновник і головний гід", "Fundador y guía principal",
                                        "Zakladatel a hlavní průvodce", "Fondator și ghid principal",
                                        "Alapító és vezető idegenvezető", "Fondateur et guide principal"),
                                Translations.of("Diver, storyteller, and the reason it all started.",
                                        "Taucher, Geschichtenerzähler und der Grund, warum alles begann.",
                                        "Дайвер, рассказчик и причина, с которой всё началось.",
                                        "Sub, narratore e il motivo per cui tutto è iniziato.",
                                        "Duiker, verhalenverteller en de reden dat het allemaal begon.",
                                        "Nurek, gawędziarz i powód, dla którego wszystko się zaczęło.",
                                        "Дайвер, оповідач і причина, з якої все почалося.",
                                        "Buceador, narrador y la razón por la que todo empezó.",
                                        "Potápěč, vypravěč a důvod, proč to všechno začalo.",
                                        "Scafandru, povestitor și motivul pentru care totul a început.",
                                        "Búvár, mesélő, és az ok, amiért az egész elkezdődött.",
                                        "Plongeur, conteur, et la raison pour laquelle tout a commencé.")),
                        member("Nour A.",
                                Translations.of("Head of experiences", "Leiterin Erlebnisse",
                                        "Руководитель по впечатлениям", "Responsabile delle esperienze",
                                        "Hoofd ervaringen", "Szefowa doświadczeń", "Керівниця напряму вражень",
                                        "Responsable de experiencias", "Vedoucí zážitků", "Responsabilă de experiențe",
                                        "Élményekért felelős vezető", "Responsable des expériences"),
                                Translations.of("Vets every partner and hunts down the hidden gems.",
                                        "Prüft jeden Partner und spürt die verborgenen Schätze auf.",
                                        "Проверяет каждого партнёра и находит скрытые жемчужины.",
                                        "Verifica ogni partner e scova le gemme nascoste.",
                                        "Controleert elke partner en spoort de verborgen pareltjes op.",
                                        "Sprawdza każdego partnera i wyszukuje ukryte perełki.",
                                        "Перевіряє кожного партнера й вишукує приховані перлини.",
                                        "Verifica a cada socio y descubre las joyas ocultas.",
                                        "Prověřuje každého partnera a vyhledává skryté klenoty.",
                                        "Verifică fiecare partener și descoperă comorile ascunse.",
                                        "Ellenőriz minden partnert, és felkutatja a rejtett gyöngyszemeket.",
                                        "Vérifie chaque partenaire et déniche les pépites cachées.")),
                        member("Karim H.",
                                Translations.of("Guest happiness", "Gästezufriedenheit", "Забота о гостях",
                                        "Felicità degli ospiti", "Gasttevredenheid", "Zadowolenie gości",
                                        "Щастя гостей", "Felicidad del huésped", "Spokojenost hostů",
                                        "Fericirea oaspeților", "Vendégelégedettség", "Satisfaction des clients"),
                                Translations.of("The friendly voice on the other end when you need help.",
                                        "Die freundliche Stimme am anderen Ende, wenn du Hilfe brauchst.",
                                        "Дружелюбный голос на другом конце, когда вам нужна помощь.",
                                        "La voce amichevole dall'altra parte quando ti serve aiuto.",
                                        "De vriendelijke stem aan de andere kant wanneer je hulp nodig hebt.",
                                        "Przyjazny głos po drugiej stronie, gdy potrzebujesz pomocy.",
                                        "Привітний голос на іншому кінці, коли вам потрібна допомога.",
                                        "La voz amable al otro lado cuando necesitas ayuda.",
                                        "Přátelský hlas na druhém konci, když potřebujete pomoc.",
                                        "Vocea prietenoasă de la celălalt capăt când ai nevoie de ajutor.",
                                        "A kedves hang a vonal másik végén, amikor segítségre van szükséged.",
                                        "La voix amicale au bout du fil quand vous avez besoin d'aide.")),
                        member("Sara M.",
                                Translations.of("Operations", "Betrieb", "Операционное управление", "Operazioni",
                                        "Operatie", "Operacje", "Операційний відділ", "Operaciones", "Provoz",
                                        "Operațiuni", "Működés", "Opérations"),
                                Translations.of("Keeps every trip running like clockwork, behind the scenes.",
                                        "Sorgt hinter den Kulissen dafür, dass jede Reise wie am Schnürchen läuft.",
                                        "За кулисами следит, чтобы каждая поездка шла как по часам.",
                                        "Dietro le quinte, fa sì che ogni viaggio funzioni come un orologio.",
                                        "Zorgt achter de schermen dat elke reis op rolletjes loopt.",
                                        "Za kulisami dba, by każda podróż działała jak w zegarku.",
                                        "За лаштунками стежить, щоб кожна подорож ішла як годинник.",
                                        "Entre bastidores, hace que cada viaje funcione como un reloj.",
                                        "V zákulisí se stará, aby každý výlet klapal jako hodinky.",
                                        "În culise, face ca fiecare călătorie să meargă ca un ceas.",
                                        "A háttérben gondoskodik róla, hogy minden utazás óramű pontossággal menjen.",
                                        "En coulisses, veille à ce que chaque voyage se déroule comme sur des roulettes."))));
    }

    private static Member member(String name, Translated<String> role, Translated<String> bio) {
        return new Member(true, name, role, bio, null);
    }
}
