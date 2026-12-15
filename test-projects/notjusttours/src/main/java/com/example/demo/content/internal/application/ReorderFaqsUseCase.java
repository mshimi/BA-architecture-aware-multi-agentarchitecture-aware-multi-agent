package com.example.demo.content.internal.application;

import com.example.demo.content.FaqEvent;
import com.example.demo.content.internal.domain.faq.Faq;
import com.example.demo.content.internal.domain.faq.FaqRepository;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import com.example.demo.shared.annotations.UseCase;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * Rewrites the whole FAQ display order from an explicit id list. The list must be an exact permutation of
 * every FAQ (active or not) — a partial list would silently invent an order for the rows it omitted, so it
 * is refused instead. One cache-busting event for the whole rewrite.
 */
@UseCase
public class ReorderFaqsUseCase {

    private final FaqRepository faqs;
    private final ApplicationEventPublisher events;

    ReorderFaqsUseCase(FaqRepository faqs, ApplicationEventPublisher events) {
        this.faqs = faqs;
        this.events = events;
    }

    @Transactional
    public void reorder(List<UUID> orderedIds) {
        List<Faq> all = faqs.findAllOrdered();
        if (orderedIds == null || new HashSet<>(orderedIds).size() != orderedIds.size()
                || orderedIds.size() != all.size()
                || !new HashSet<>(orderedIds).equals(all.stream().map(Faq::id).collect(Collectors.toSet()))) {
            throw new IllegalArgumentException(
                    "orderedIds must name every FAQ exactly once (" + all.size() + " exist)");
        }
        Map<UUID, Faq> byId = all.stream().collect(Collectors.toMap(Faq::id, Function.identity()));
        for (int position = 0; position < orderedIds.size(); position++) {
            byId.get(orderedIds.get(position)).moveTo(position + 1);
        }
        faqs.saveAll(all);
        events.publishEvent(new FaqEvent.Changed());
    }
}
