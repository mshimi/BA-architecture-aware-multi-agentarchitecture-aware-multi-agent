package com.example.demo.content;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.content.internal.domain.faq.Faq;
import com.example.demo.content.internal.domain.faq.FaqCategory;
import com.example.demo.content.internal.domain.faq.FaqDefaults;
import com.example.demo.content.internal.domain.faq.FaqRepository;
import com.example.demo.language.Language;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * The startup seeder fills the {@code faqs} table with the built-in FAQs (stable ids, every language) and is
 * idempotent — the count stays exactly the seed size across restarts.
 */
@SpringBootTest
class FaqSeederIntegrationTest {

    @Autowired
    FaqRepository faqs;

    @Test
    void seedsTheBuiltInFaqsInEveryLanguage() {
        assertThat(faqs.count()).isEqualTo(6);

        Faq payUpfront = faqs.findAllById(List.of(FaqDefaults.PAY_UPFRONT)).stream().findFirst().orElseThrow();
        assertThat(payUpfront.category()).isEqualTo(FaqCategory.PAYMENT);
        assertThat(payUpfront.question().raw()).hasSize(Language.values().length);
        assertThat(payUpfront.answer().raw()).hasSize(Language.values().length);
        assertThat(payUpfront.question().get(Language.ENGLISH)).isEqualTo("Do I need to pay the full amount upfront?");
        assertThat(payUpfront.answer().get(Language.GERMAN)).contains("Anzahlung");
    }
}
