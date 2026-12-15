package com.example.demo.content;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.content.internal.application.EditFaqUseCase;
import com.example.demo.content.internal.application.ReorderFaqsUseCase;
import com.example.demo.content.internal.domain.faq.Faq;
import com.example.demo.content.internal.domain.faq.FaqCategory;
import com.example.demo.content.internal.domain.faq.FaqRepository;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * FAQ edit + reorder: an edit replaces texts in place (position and active state untouched), the reorder
 * rewrites the whole sequence and refuses partial lists — a missing id would silently invent an order for
 * the rows it omitted. The startup seeder provides the rows.
 */
@SpringBootTest
@Transactional
class FaqEditReorderIntegrationTest {

    @Autowired
    FaqRepository faqs;

    @Autowired
    EditFaqUseCase edit;

    @Autowired
    ReorderFaqsUseCase reorder;

    @Test
    void editReplacesTextsButKeepsPositionAndState() {
        Faq target = faqs.findAllOrdered().getFirst();
        int position = target.sortOrder();

        edit.edit(target.id(), FaqCategory.PAYMENT,
                new Translated<>(java.util.Map.of(Language.ENGLISH, "Edited question?")),
                new Translated<>(java.util.Map.of(Language.ENGLISH, "Edited answer.")));

        Faq reloaded = faqs.findById(target.id()).orElseThrow();
        assertThat(reloaded.question().getExact(Language.ENGLISH)).contains("Edited question?");
        assertThat(reloaded.category()).isEqualTo(FaqCategory.PAYMENT);
        assertThat(reloaded.sortOrder()).isEqualTo(position);
        assertThat(reloaded.active()).isTrue();
    }

    @Test
    void reorderRewritesTheWholeSequence() {
        List<UUID> reversed = new ArrayList<>(faqs.findAllOrdered().stream().map(Faq::id).toList());
        Collections.reverse(reversed);

        reorder.reorder(reversed);

        assertThat(faqs.findAllOrdered().stream().map(Faq::id).toList()).isEqualTo(reversed);
    }

    @Test
    void aPartialListIsRefused() {
        List<UUID> partial = faqs.findAllOrdered().stream().map(Faq::id).limit(2).toList();
        assertThatThrownBy(() -> reorder.reorder(partial)).isInstanceOf(IllegalArgumentException.class);
    }
}
