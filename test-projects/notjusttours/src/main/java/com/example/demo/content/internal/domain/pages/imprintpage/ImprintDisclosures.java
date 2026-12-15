package com.example.demo.content.internal.domain.pages.imprintpage;

import com.example.demo.content.internal.domain.pages.Clause;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import java.util.List;

/**
 * The statutory statements below the imprint's fact cards — responsibility for content (§ 18(2) MStV), the consumer
 * arbitration declaration (§ 36 VSBG), and the liability and copyright notices. Stable {@link #key()} is
 * {@code "imprintDisclosures"}; each hides independently.
 *
 * <p>Reuses {@link Clause} even though the imprint renders these as plain headed blocks rather than a numbered,
 * anchored list: they are the same thing — a heading over a body of legal prose — and giving them their own record
 * would duplicate the shape and the markdown contract for no gain. The anchors are unused by the imprint's layout
 * today but cost nothing and make a clause linkable if the layout ever grows a table of contents.
 *
 * <p>English only by default, like the rest of the legal set.
 */
public record ImprintDisclosures(String key, boolean visible, List<Clause> disclosures) implements Section {

    /** The stable section key for the imprint disclosures. */
    public static final String KEY = "imprintDisclosures";

    public ImprintDisclosures {
        disclosures = disclosures == null ? List.of() : List.copyOf(disclosures);
    }

    /** The built-in default disclosures — shown, five statements, the copy the storefront shipped with. */
    public static ImprintDisclosures defaults() {
        return new ImprintDisclosures(KEY, true, List.of(
                clause("responsible-for-content", "Responsible for content", """
                        {managingDirector}, {street}, {postalCode} {city}, {country} — pursuant to § 18(2) MStV."""),

                clause("dispute-resolution", "Consumer dispute resolution", """
                        We are neither obliged nor willing to take part in dispute resolution proceedings before a \
                        consumer arbitration board (Verbraucherschlichtungsstelle) under the German VSBG. Your right \
                        to go to court is unaffected — and contacting us directly is almost always faster."""),

                clause("liability-content", "Liability for content", """
                        We take care that the information on this site is accurate and current, but we cannot \
                        guarantee it. As a service provider we are responsible for our own content under general law; \
                        we are not obliged to monitor third-party information transmitted or stored on our behalf, or \
                        to investigate circumstances indicating unlawful activity. Obligations to remove or block the \
                        use of information under general law remain unaffected — liability attaches only from the \
                        point we become aware of a specific infringement, and we remove such content immediately once \
                        we do."""),

                clause("liability-links", "Liability for links", """
                        Our site links to external sites we do not control, so we cannot accept responsibility for \
                        their content. Linked pages were checked for unlawful content when the link was created and \
                        none was apparent. Permanent monitoring without concrete evidence of an infringement is not \
                        reasonable; we remove links immediately if we become aware of one."""),

                clause("copyright", "Copyright", """
                        Content and works on these pages are protected by copyright. Reproduction, editing, \
                        distribution and any form of exploitation beyond the limits of copyright require our written \
                        consent, or that of the respective rights holder. Downloads and copies of this site are \
                        permitted for private, non-commercial use. Where content here is not ours, third-party rights \
                        are respected and such content is marked as such — please tell us if you notice an \
                        infringement and we will remove it promptly.""")));
    }

    private static Clause clause(String anchor, String heading, String body) {
        return new Clause(true, anchor, Translations.englishOnly(heading), Translations.englishOnly(body));
    }
}
