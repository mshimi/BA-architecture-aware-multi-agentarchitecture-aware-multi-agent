package com.example.demo.content;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.content.internal.application.SavePageContentUseCase;
import com.example.demo.content.internal.domain.pages.homepage.Hero;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

/**
 * Saving a page publishes {@link ContentEvent.PageContentSaved} — the signal the cache-revalidation listener reacts to
 * to bust the frontend's forever-cached content.
 */
@SpringBootTest
@RecordApplicationEvents
@Transactional
class ContentEventIntegrationTest {

    @Autowired
    SavePageContentUseCase save;

    @Autowired
    ApplicationEvents events;

    @Test
    void savingAPagePublishesPageContentSaved() {
        save.replaceSections("home", List.of(Hero.defaults()), UUID.randomUUID());

        assertThat(events.stream(ContentEvent.PageContentSaved.class))
                .anyMatch(event -> event.pageKey().equals("home"));
    }
}
