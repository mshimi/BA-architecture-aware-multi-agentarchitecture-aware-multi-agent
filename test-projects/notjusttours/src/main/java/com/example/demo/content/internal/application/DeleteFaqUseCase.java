package com.example.demo.content.internal.application;

import com.example.demo.content.FaqEvent;
import com.example.demo.content.internal.domain.faq.FaqRepository;
import com.example.demo.shared.annotations.UseCase;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/** Removes a FAQ (idempotent — a no-op if it's already gone) and busts the storefront's FAQ cache. */
@UseCase
public class DeleteFaqUseCase {

    private final FaqRepository faqs;
    private final ApplicationEventPublisher events;

    DeleteFaqUseCase(FaqRepository faqs, ApplicationEventPublisher events) {
        this.faqs = faqs;
        this.events = events;
    }

    @Transactional
    public void delete(UUID id) {
        if (faqs.findById(id).isEmpty()) {
            return;
        }
        faqs.deleteById(id);
        events.publishEvent(new FaqEvent.Changed());
    }
}
