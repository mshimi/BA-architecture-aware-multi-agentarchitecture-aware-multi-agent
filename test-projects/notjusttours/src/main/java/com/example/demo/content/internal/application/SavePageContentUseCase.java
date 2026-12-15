package com.example.demo.content.internal.application;

import com.example.demo.content.internal.domain.PageContent;
import com.example.demo.content.internal.domain.PageContentRepository;
import com.example.demo.content.internal.domain.pages.InvalidPageSectionsException;
import com.example.demo.content.internal.domain.pages.PageDefaults;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.UnknownPageException;
import com.example.demo.shared.annotations.UseCase;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Saves a page's sections — the whole ordered list, replaced wholesale (the page is edited and saved as a unit).
 * Upserts by key, creating the row on first save, so a page's built-in defaults stand until then. The key must name a
 * registered {@link PageDefaults page}, so a typo can never create a junk content row.
 *
 * <p>The stored form is one schemaless JSON document, so the structural invariants are checked here rather than by the
 * database: every section needs a non-blank {@link Section#key() key}, no two may share one (the image editor and the
 * admin's section addressing both find a section <em>by</em> key), and a section's type must be one the page is
 * composed of — otherwise a foreign section sits in the document forever, rendered by nothing.
 */
@UseCase
public class SavePageContentUseCase {

    private final PageContentRepository pages;

    SavePageContentUseCase(PageContentRepository pages) {
        this.pages = pages;
    }

    /** Replace all of a page's sections (creating the page on first save). */
    @Transactional
    public void replaceSections(String pageKey, List<Section> sections, UUID updatedBy) {
        if (!PageDefaults.isRegistered(pageKey)) {
            throw new UnknownPageException(pageKey);
        }
        List<Section> incoming = sections == null ? List.of() : sections;
        validate(pageKey, incoming);

        PageContent page = pages.findByKey(pageKey).orElse(null);
        if (page == null) {
            pages.save(PageContent.of(pageKey, incoming, updatedBy));
        } else {
            page.replaceSections(incoming, updatedBy);
            pages.save(page);
        }
    }

    private void validate(String pageKey, List<Section> sections) {
        Set<Class<?>> allowed = PageDefaults.allowedSectionTypes(pageKey);
        Set<String> seen = new HashSet<>();
        for (Section section : sections) {
            if (section == null) {
                throw new InvalidPageSectionsException("a section is missing from the list");
            }
            String key = section.key();
            if (key == null || key.isBlank()) {
                throw new InvalidPageSectionsException(
                        "every section needs a key — '" + Section.typeName(section) + "' has none");
            }
            if (!seen.add(key)) {
                throw new InvalidPageSectionsException("two sections share the key '" + key + "'");
            }
            if (!allowed.contains(section.getClass())) {
                throw new InvalidPageSectionsException("section type '" + Section.typeName(section)
                        + "' does not belong on page '" + pageKey + "'");
            }
        }
    }
}
