package com.example.demo.content.internal.application;

import com.example.demo.content.internal.domain.PageContent;
import com.example.demo.content.internal.domain.PageContentRepository;
import com.example.demo.content.internal.domain.pages.PageDefaults;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.UnknownPageException;
import com.example.demo.media.DeleteMediaUseCase;
import com.example.demo.shared.annotations.UseCase;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;

/**
 * Removes the image at the addressed slot of a page ({@code sectionKey} + a slash {@code path}) — empties the slot in
 * the page content and deletes the underlying media. A no-op if the slot is already empty.
 */
@UseCase
public class RemovePageImageUseCase {

    private final PageContentRepository pages;
    private final SavePageContentUseCase save;
    private final DeleteMediaUseCase deleteMedia;

    RemovePageImageUseCase(PageContentRepository pages, SavePageContentUseCase save, DeleteMediaUseCase deleteMedia) {
        this.pages = pages;
        this.save = save;
        this.deleteMedia = deleteMedia;
    }

    @Transactional
    public void remove(String pageKey, String sectionKey, String path, java.util.UUID updatedBy) {
        List<Section> sections = currentSections(pageKey);
        PageSectionImages.Edit edit = PageSectionImages.clearImage(sections, sectionKey, path);
        if (edit.previousMediaId() == null) {
            return; // nothing in the slot — nothing to remove
        }
        save.replaceSections(pageKey, edit.sections(), updatedBy);
        deleteMedia.execute(new DeleteMediaUseCase.ById(edit.previousMediaId()));
    }

    private List<Section> currentSections(String pageKey) {
        return pages.findByKey(pageKey).map(PageContent::sections)
                .or(() -> PageDefaults.forKey(pageKey))
                .orElseThrow(() -> new UnknownPageException(pageKey));
    }
}
