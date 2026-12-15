package com.example.demo.content.internal.application;

import com.example.demo.content.FaqEvent;
import com.example.demo.content.internal.domain.faq.Faq;
import com.example.demo.content.internal.domain.faq.FaqRepository;
import com.example.demo.shared.annotations.UseCase;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/** Activates / deactivates a FAQ. Only active FAQs are served to the storefront; a real change busts its cache. */
@UseCase
public class SetFaqActiveUseCase {

    private final FaqRepository faqs;
    private final ApplicationEventPublisher events;

    SetFaqActiveUseCase(FaqRepository faqs, ApplicationEventPublisher events) {
        this.faqs = faqs;
        this.events = events;
    }

    @Transactional
    public void setActive(UUID id, boolean active) {
        Faq faq = faqs.findById(id).orElseThrow(() -> new NoSuchElementException("No FAQ " + id));
        if (faq.active() == active) {
            return; // no change — don't touch the row or bust the cache
        }
        if (active) {
            faq.activate();
        } else {
            faq.deactivate();
        }
        faqs.save(faq);
        events.publishEvent(new FaqEvent.Changed());
    }
}
