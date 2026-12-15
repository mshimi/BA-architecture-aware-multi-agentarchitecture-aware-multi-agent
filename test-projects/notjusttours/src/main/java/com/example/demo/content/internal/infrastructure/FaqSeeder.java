package com.example.demo.content.internal.infrastructure;

import com.example.demo.content.internal.domain.faq.FaqDefaults;
import com.example.demo.content.internal.domain.faq.FaqRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pre-fills the {@code faqs} table with the built-in {@link FaqDefaults} on startup. Idempotent: it only seeds when
 * the table is empty, so restarts and re-deploys never duplicate. The FAQs keep stable ids (from {@code FaqDefaults}),
 * so a page's FAQ section can reference them.
 */
@Component
class FaqSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(FaqSeeder.class);

    private final FaqRepository faqs;

    FaqSeeder(FaqRepository faqs) {
        this.faqs = faqs;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (faqs.count() > 0) {
            return;
        }
        int seeded = faqs.saveAll(FaqDefaults.all()).size();
        log.info("Seeded {} default FAQs", seeded);
    }
}
