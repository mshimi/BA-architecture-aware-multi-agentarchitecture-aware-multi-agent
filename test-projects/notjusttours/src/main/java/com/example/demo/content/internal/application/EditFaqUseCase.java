package com.example.demo.content.internal.application;

import com.example.demo.content.FaqEvent;
import com.example.demo.content.internal.domain.faq.Faq;
import com.example.demo.content.internal.domain.faq.FaqCategory;
import com.example.demo.content.internal.domain.faq.FaqRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * Replaces a FAQ's category and translated texts, and busts the storefront's FAQ cache. The event is
 * published by hand ({@link Faq} is not an aggregate root), same as the create path — forgetting it would
 * leave the storefront serving the old answer until the next unrelated FAQ change.
 */
@UseCase
public class EditFaqUseCase {

    private final FaqRepository faqs;
    private final ApplicationEventPublisher events;

    EditFaqUseCase(FaqRepository faqs, ApplicationEventPublisher events) {
        this.faqs = faqs;
        this.events = events;
    }

    @Transactional
    public void edit(UUID id, FaqCategory category, Translated<String> question, Translated<String> answer) {
        Faq faq = faqs.findById(id).orElseThrow(() -> new NoSuchElementException("No FAQ with id " + id));
        faq.edit(category, question, answer);
        faqs.save(faq);
        events.publishEvent(new FaqEvent.Changed());
    }
}
