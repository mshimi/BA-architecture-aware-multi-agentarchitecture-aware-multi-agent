package com.example.demo.content.internal.domain.faq;

import com.example.demo.shared.domain.i18n.Translated;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A single frequently-asked question — a reusable, translatable Q&amp;A owned by the content module and grouped by
 * {@link FaqCategory}. FAQs live independently of any page (they could back a dedicated FAQ page too); a page's FAQ
 * section references the ones it shows by id. The {@code question} / {@code answer} are {@link Translated} and stored
 * as {@code jsonb}. An admin can activate / deactivate a FAQ; only {@code active} ones are served to the storefront.
 * Seeded on startup — see {@code FaqSeeder}.
 */
@Entity
@Table(name = "faqs")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Faq {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FaqCategory category;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Translated<String> question;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Translated<String> answer;

    @Column(name = "sort_order")
    private int sortOrder;

    @Column(nullable = false)
    private boolean active;

    private Faq(UUID id, FaqCategory category, Translated<String> question, Translated<String> answer, int sortOrder,
            boolean active) {
        this.id = Objects.requireNonNull(id, "id");
        this.category = Objects.requireNonNull(category, "category");
        this.question = Objects.requireNonNull(question, "question");
        this.answer = Objects.requireNonNull(answer, "answer");
        this.sortOrder = sortOrder;
        this.active = active;
    }

    /** Build a FAQ with an explicit id (used by the seed so ids are stable and a page section can reference them). */
    public static Faq of(UUID id, FaqCategory category, Translated<String> question, Translated<String> answer,
            int sortOrder) {
        return new Faq(id, category, question, answer, sortOrder, true);
    }

    /** Create a brand-new, active FAQ with a fresh id (admin add). */
    public static Faq create(FaqCategory category, Translated<String> question, Translated<String> answer,
            int sortOrder) {
        return new Faq(UUID.randomUUID(), category, question, answer, sortOrder, true);
    }

    /** Replace category and translated texts — the admin edit. Display position and active state stay put. */
    public void edit(FaqCategory category, Translated<String> question, Translated<String> answer) {
        this.category = Objects.requireNonNull(category, "category");
        this.question = Objects.requireNonNull(question, "question");
        this.answer = Objects.requireNonNull(answer, "answer");
    }

    /** Place this FAQ at the given display position (the reorder use case rewrites the whole sequence). */
    public void moveTo(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public void activate() {
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }

    public UUID id() {
        return id;
    }

    public FaqCategory category() {
        return category;
    }

    public Translated<String> question() {
        return question;
    }

    public Translated<String> answer() {
        return answer;
    }

    public int sortOrder() {
        return sortOrder;
    }

    public boolean active() {
        return active;
    }
}
