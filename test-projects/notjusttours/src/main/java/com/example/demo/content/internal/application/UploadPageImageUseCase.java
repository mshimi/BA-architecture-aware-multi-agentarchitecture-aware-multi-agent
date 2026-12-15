package com.example.demo.content.internal.application;

import com.example.demo.content.internal.domain.PageContent;
import com.example.demo.content.internal.domain.PageContentRepository;
import com.example.demo.content.internal.domain.pages.PageDefaults;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.UnknownPageException;
import com.example.demo.media.DeleteMediaUseCase;
import com.example.demo.media.MediaType;
import com.example.demo.media.UploadMediaUseCase;
import com.example.demo.shared.annotations.UseCase;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Uploads an image <strong>file</strong> for a page and stores the resulting media id into the addressed slot of the
 * page's content ({@code sectionKey} + a slash {@code path}, e.g. {@code hero}/{@code background} or {@code services}/
 * {@code cards/0/background}). The admin never handles a media id: it uploads a file, the media module stores it, and
 * the id lands in the page. Replacing an existing image deletes the old media. Public media — the storefront shows it.
 */
@UseCase
public class UploadPageImageUseCase {

    private static final String ENTITY_TYPE = "content_image";

    private final PageContentRepository pages;
    private final SavePageContentUseCase save;
    private final UploadMediaUseCase uploadMedia;
    private final DeleteMediaUseCase deleteMedia;

    UploadPageImageUseCase(PageContentRepository pages, SavePageContentUseCase save, UploadMediaUseCase uploadMedia,
            DeleteMediaUseCase deleteMedia) {
        this.pages = pages;
        this.save = save;
        this.uploadMedia = uploadMedia;
        this.deleteMedia = deleteMedia;
    }

    @Transactional
    public UUID upload(String pageKey, String sectionKey, String path, MultipartFile file, UUID updatedBy) {
        List<Section> sections = currentSections(pageKey);
        UUID mediaId = uploadMedia.execute(new UploadMediaUseCase.Command(
                ENTITY_TYPE, pageKey, MediaType.IMAGE, UploadMediaUseCase.MediaAccessInput.publicAccess(), file))
                .mediaId();

        PageSectionImages.Edit edit = PageSectionImages.setImage(sections, sectionKey, path, mediaId);
        save.replaceSections(pageKey, edit.sections(), updatedBy);

        if (edit.previousMediaId() != null && !edit.previousMediaId().equals(mediaId)) {
            deleteMedia.execute(new DeleteMediaUseCase.ById(edit.previousMediaId()));
        }
        return mediaId;
    }

    private List<Section> currentSections(String pageKey) {
        return pages.findByKey(pageKey).map(PageContent::sections)
                .or(() -> PageDefaults.forKey(pageKey))
                .orElseThrow(() -> new UnknownPageException(pageKey));
    }
}
