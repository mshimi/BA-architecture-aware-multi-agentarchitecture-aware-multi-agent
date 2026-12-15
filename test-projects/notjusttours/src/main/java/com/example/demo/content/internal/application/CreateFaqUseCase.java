package com.example.demo.content.internal.application;

import com.example.demo.content.FaqEvent;
import com.example.demo.content.internal.domain.faq.Faq;
import com.example.demo.content.internal.domain.faq.FaqCategory;
import com.example.demo.content.internal.domain.faq.FaqRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/** Adds a new (active) FAQ, appended at the end of the list, and busts the storefront's FAQ cache. */
@UseCase
public class CreateFaqUseCase {

    private final FaqRepository faqs;
    private final ApplicationEventPublisher events;

    CreateFaqUseCase(FaqRepository faqs, ApplicationEventPublisher events) {
        this.faqs = faqs;
        this.events = events;
    }

    @Transactional
    public UUID create(FaqCategory category, Translated<String> question, Translated<String> answer) {
        Faq faq = Faq.create(category, question, answer, faqs.maxSortOrder() + 1);
        faqs.save(faq);
        events.publishEvent(new FaqEvent.Changed());
        return faq.id();
    }
}
