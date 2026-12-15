package com.example.demo.excursionref.internal.application;

import com.example.demo.excursionref.BookingFieldType;
import com.example.demo.excursionref.BookingFieldUseCase;
import com.example.demo.excursionref.CategoryUseCase;
import com.example.demo.excursionref.InfoItemUseCase;
import com.example.demo.excursionref.InfoType;
import com.example.demo.excursionref.PrefillSource;
import com.example.demo.excursionref.ReviewPointUseCase;
import com.example.demo.excursionref.TagUseCase;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * One-transaction PATCH composition for the five reference aggregates (W5). A PATCH endpoint composes
 * several group commands (name + state + sort order…); each use case is its own {@code @Transactional}
 * unit, so a failing later group used to leave the earlier ones committed while the client saw an error —
 * the admin UI's state and the server diverged. Routing the composition through these {@code @Transactional}
 * methods joins the calls into one transaction ({@code REQUIRED} propagation): all supplied groups land, or
 * none do. The group semantics themselves are unchanged and stay documented on the endpoints; {@code null}
 * always means "leave this group untouched".
 *
 * <p>Used by the PATCH endpoints and by the Excel importer (making each imported row atomic as well).
 * Public only within {@code internal} — the web layer lives in a sibling internal package.
 */
@Component
public class ExcursionRefPatches {

    private final CategoryUseCase categories;
    private final TagUseCase tags;
    private final InfoItemUseCase infoItems;
    private final ReviewPointUseCase reviewPoints;
    private final BookingFieldUseCase bookingFields;

    ExcursionRefPatches(CategoryUseCase categories, TagUseCase tags, InfoItemUseCase infoItems,
                        ReviewPointUseCase reviewPoints, BookingFieldUseCase bookingFields) {
        this.categories = categories;
        this.tags = tags;
        this.infoItems = infoItems;
        this.reviewPoints = reviewPoints;
        this.bookingFields = bookingFields;
    }

    @Transactional
    public void patchCategory(UUID id, Translated<String> name, Boolean active, Integer sortOrder) {
        if (name != null) {
            categories.updateName(new CategoryUseCase.UpdateName(id, name));
        }
        if (active != null) {
            categories.changeState(new CategoryUseCase.ChangeState(id, active));
        }
        if (sortOrder != null) {
            categories.changeSortOrder(new CategoryUseCase.ChangeSortOrder(id, sortOrder));
        }
    }

    @Transactional
    public void patchTag(UUID id, Translated<String> name, Boolean active) {
        if (name != null) {
            tags.updateName(new TagUseCase.UpdateName(id, name));
        }
        if (active != null) {
            tags.changeState(new TagUseCase.ChangeState(id, active));
        }
    }

    @Transactional
    public void patchInfoItem(UUID id, Translated<String> text, InfoType type, Boolean active, Integer sortOrder) {
        if (text != null) {
            infoItems.updateText(new InfoItemUseCase.UpdateText(id, text));
        }
        if (type != null) {
            infoItems.changeType(new InfoItemUseCase.ChangeType(id, type));
        }
        if (active != null) {
            infoItems.changeState(new InfoItemUseCase.ChangeState(id, active));
        }
        if (sortOrder != null) {
            infoItems.changeSortOrder(new InfoItemUseCase.ChangeSortOrder(id, sortOrder));
        }
    }

    /** The label group carries the icon (send {@code ""} to clear it); see the endpoint Javadoc. */
    @Transactional
    public void patchReviewPoint(UUID id, Translated<String> label, String iconKey, Boolean active,
                                 Integer sortOrder) {
        if (label != null) {
            reviewPoints.update(new ReviewPointUseCase.Update(id, label, iconKey));
        }
        if (active != null) {
            reviewPoints.changeState(new ReviewPointUseCase.ChangeState(id, active));
        }
        if (sortOrder != null) {
            reviewPoints.changeSortOrder(new ReviewPointUseCase.ChangeSortOrder(id, sortOrder));
        }
    }

    /** The label group carries placeholder/help/prefill; the type group carries the options. */
    @Transactional
    public void patchBookingField(UUID id, Translated<String> label, Translated<String> placeholder,
                                  Translated<String> helpText, PrefillSource prefillSource,
                                  BookingFieldType type, List<String> selectOptions,
                                  Boolean active, Integer sortOrder) {
        if (label != null) {
            bookingFields.updateContent(new BookingFieldUseCase.UpdateContent(
                    id, label, placeholder, helpText, prefillSource));
        }
        if (type != null) {
            bookingFields.configure(new BookingFieldUseCase.Configure(id, type, selectOptions));
        }
        if (active != null) {
            bookingFields.changeState(new BookingFieldUseCase.ChangeState(id, active));
        }
        if (sortOrder != null) {
            bookingFields.changeSortOrder(new BookingFieldUseCase.ChangeSortOrder(id, sortOrder));
        }
    }
}
