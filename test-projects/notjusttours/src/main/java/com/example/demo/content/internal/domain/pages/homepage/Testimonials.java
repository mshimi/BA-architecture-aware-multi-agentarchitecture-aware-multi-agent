package com.example.demo.content.internal.domain.pages.homepage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * The home page <strong>testimonials</strong> section — header copy only: {@code eyebrow} / {@code heading} /
 * {@code subheading}, plus the section-wide {@code visible} toggle. Its stable {@link #key()} is
 * {@code "testimonials"}.
 *
 * <p><strong>The quotes and the rating badge are deliberately NOT content any more.</strong> They were —
 * three invented quotes and a fabricated "4.9 · 12,000+ reviews" badge shipped as defaults — and that was a
 * trust liability. The storefront now renders REAL reviews from the review module's 24-hour snapshot
 * ({@code GET /api/public/reviews/testimonials}) and hides the section entirely when nothing eligible
 * exists; what an admin edits here is the frame, never the proof. Rows saved before the slimming still carry
 * the old fields in their JSON — Jackson ignores properties the record no longer knows, which
 * {@code TestimonialsJsonTest} pins.
 */
public record Testimonials(String key, boolean visible, Translated<String> eyebrow, Translated<String> heading,
        Translated<String> subheading) implements Section {

    /** The stable section key for the testimonials block. */
    public static final String KEY = "testimonials";

    /** The built-in default header copy, in every language — the frame around the real reviews. */
    public static Testimonials defaults() {
        return new Testimonials(
                KEY,
                true,
                Translations.of("Testimonials",
                        "Erfahrungsberichte",
                        "Отзывы",
                        "Testimonianze",
                        "Ervaringen",
                        "Opinie",
                        "Відгуки",
                        "Testimonios",
                        "Reference",
                        "Testimoniale",
                        "Vélemények",
                        "Témoignages"),
                Translations.of("Travellers love us",
                        "Reisende lieben uns",
                        "Путешественники нас любят",
                        "I viaggiatori ci adorano",
                        "Reizigers zijn dol op ons",
                        "Podróżni nas uwielbiają",
                        "Мандрівники нас люблять",
                        "A los viajeros les encantamos",
                        "Cestovatelé nás milují",
                        "Călătorii ne iubesc",
                        "Az utazók imádnak minket",
                        "Les voyageurs nous adorent"),
                Translations.of("Don't just take our word for it — here's what recent guests had to say.",
                        "Verlassen Sie sich nicht nur auf unser Wort – das sagen unsere jüngsten Gäste.",
                        "Не верьте нам на слово — вот что говорят наши недавние гости.",
                        "Non fidarti solo delle nostre parole — ecco cosa dicono i nostri ospiti recenti.",
                        "Geloof ons niet zomaar — dit is wat recente gasten zeiden.",
                        "Nie wierz nam na słowo — oto co mówią nasi niedawni goście.",
                        "Не вірте нам на слово — ось що кажуть наші нещодавні гості.",
                        "No solo te fíes de nuestra palabra: esto es lo que dicen nuestros huéspedes recientes.",
                        "Nevěřte jen našim slovům — tohle říkají naši nedávní hosté.",
                        "Nu ne crede doar pe cuvânt — iată ce spun oaspeții noștri recenți.",
                        "Ne csak nekünk higgy — íme, mit mondtak nemrégi vendégeink.",
                        "Ne nous croyez pas sur parole — voici ce qu'ont dit nos récents clients."));
    }
}
