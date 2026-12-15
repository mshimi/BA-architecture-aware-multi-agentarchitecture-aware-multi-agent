package com.example.demo.content.internal.application;

import com.example.demo.content.ContentEvent;
import com.example.demo.content.internal.domain.PageContentRepository;
import com.example.demo.content.internal.domain.pages.PageDefaults;
import com.example.demo.content.internal.domain.pages.UnknownPageException;
import com.example.demo.shared.annotations.UseCase;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * Drops a page's saved override so its built-in {@link PageDefaults defaults} are served again — the way back from an
 * edit that went wrong. Without this a page is a one-way door: the first save creates the row and the shipped copy
 * becomes unreachable, since {@code visible} only hides sections and there is no draft to discard.
 *
 * <p>Idempotent: resetting a page that was never saved is a no-op. Busts the frontend's forever-cached content the same
 * way a save does — the page's rendered content changes either way.
 *
 * <p>Images uploaded into the dropped sections are not deleted here; they become orphans for the media module's sweeper
 * to collect, exactly as they already do when a wholesale save drops a section.
 */
@UseCase
public class ResetPageContentUseCase {

    private final PageContentRepository pages;
    private final ApplicationEventPublisher events;

    ResetPageContentUseCase(PageContentRepository pages, ApplicationEventPublisher events) {
        this.pages = pages;
        this.events = events;
    }

    /** Delete the saved override for {@code pageKey}; the page's defaults stand again. */
    @Transactional
    public void reset(String pageKey) {
        if (!PageDefaults.isRegistered(pageKey)) {
            throw new UnknownPageException(pageKey);
        }
        if (pages.findByKey(pageKey).isEmpty()) {
            return;
        }
        pages.deleteByKey(pageKey);
        events.publishEvent(new ContentEvent.PageContentSaved(pageKey));
    }
}
