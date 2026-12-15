package com.example.demo.content.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.content.ContentEvent;
import com.example.demo.content.internal.domain.pages.UnknownPageException;
import com.example.demo.content.internal.queries.PageContentQueries;
import com.example.demo.language.Language;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

/**
 * SEO batch 3's static-page readiness flags: upsert per registered page key, implied English dropped on
 * write and re-implied on read, unknown keys refused with the same guard the content save has, and every
 * replace raising {@link ContentEvent.PageReadinessChanged} so the frontend's content cache busts.
 */
@SpringBootTest
@RecordApplicationEvents
@Transactional
class PageLocaleReadinessIntegrationTest {

    @Autowired
    SetPageLocaleReadinessUseCase readiness;

    @Autowired
    PageContentQueries queries;

    @Autowired
    ApplicationEvents events;

    @Test
    void replaceUpsertsDropsImpliedEnglishAndPublishesTheCacheBustEvent() {
        readiness.replace("about", Set.of(Language.ENGLISH, Language.GERMAN, Language.RUSSIAN), UUID.randomUUID());

        assertThat(queries.localeReadiness("about")).containsExactly("en", "de", "ru");
        assertThat(queries.localeReadiness()).containsEntry("about", java.util.List.of("en", "de", "ru"));
        assertThat(events.stream(ContentEvent.PageReadinessChanged.class))
                .anyMatch(event -> event.pageKey().equals("about"));

        // second replace shrinks the set on the SAME row (upsert, not append)
        readiness.replace("about", Set.of(Language.GERMAN), UUID.randomUUID());
        assertThat(queries.localeReadiness("about")).containsExactly("en", "de");
    }

    @Test
    void aPageWithoutARowReadsAsEnglishOnlyAndNeverAppearsInTheMap() {
        assertThat(queries.localeReadiness("faq")).containsExactly("en");
        assertThat(queries.localeReadiness()).doesNotContainKey("faq");
    }

    @Test
    void anUnregisteredKeyIsRefusedBeforeItCanCreateAJunkRow() {
        assertThatThrownBy(() -> readiness.replace("no-such-page", Set.of(Language.GERMAN), UUID.randomUUID()))
                .isInstanceOf(UnknownPageException.class);
    }
}
