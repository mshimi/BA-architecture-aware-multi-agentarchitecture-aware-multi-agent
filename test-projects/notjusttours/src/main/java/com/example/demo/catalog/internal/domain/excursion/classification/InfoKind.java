package com.example.demo.catalog.internal.domain.excursion.classification;

/**
 * Which "what's included" section an info item belongs to — the catalog's own vocabulary for the four sections
 * of an excursion's info block, mirroring (but not importing) the {@code excursionref} module's
 * {@code InfoType}. Used both for the shared, admin-curated items an excursion <em>references</em> by id and for
 * the {@link CustomInfoItem custom items} an excursion <em>owns</em> outright.
 *
 * <p>{@link #NOTICE} is a shared-only kind: notices are curated centrally and can be referenced, but an excursion
 * cannot author its own — see {@link #customAuthorable()}. That is deliberate; a separate excursion-specific
 * treatment for notices is planned and should not be pre-empted by free-text notices here.
 */
public enum InfoKind {

    /** What's included in the excursion price. */
    INCLUSION,

    /** What's not included. */
    EXCLUSION,

    /** What guests should bring. */
    WHAT_TO_BRING,

    /** An important notice — reference-only, never custom-authored on an excursion. */
    NOTICE;

    /** Whether an excursion may author its own item of this kind (everything but {@link #NOTICE}). */
    public boolean customAuthorable() {
        return this != NOTICE;
    }
}
