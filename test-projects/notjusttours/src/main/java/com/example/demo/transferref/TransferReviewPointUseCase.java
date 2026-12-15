package com.example.demo.transferref;

import com.example.demo.shared.domain.i18n.NoBlankTranslations;
import com.example.demo.shared.domain.i18n.RequiredLanguages;
import com.example.demo.shared.domain.i18n.Translated;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

/**
 * The single write API for the {@code TransferReviewPoint} aggregate (one use case per aggregate): an
 * admin-defined rating topic for transfer reviews ("driver", "punctuality", "flight pickup"). Register a
 * point (translated label, icon, the {@link RouteRule routes} it applies to) and edit it — including its
 * active state.
 *
 * <p><strong>Only two methods, deliberately.</strong> The sibling aggregates split editing across
 * {@code updateX} + {@code changeState}, which the module's own {@code docs/IMPROVEMENTS.md} (F1) records as
 * two defects: a half-supplied field group silently no-ops, and the controller runs the calls in separate
 * transactions. Here every facet is independently optional, so one command covers a whole PATCH in one
 * transaction and neither defect is expressible.
 */
public interface TransferReviewPointUseCase {

    /**
     * Register a new (inactive) point; the slug is derived from the English label and must be unique —
     * a clash raises {@link TransferRefException.SlugAlreadyExists}. Returns its generated id.
     */
    UUID create(Create command);

    /**
     * Edit a point. PATCH semantics: every field is optional and {@code null} leaves that facet untouched;
     * a blank {@code iconKey} clears the icon; an empty {@code routes} list parks the point (it then applies
     * nowhere without being deactivated).
     */
    void update(Update command);

    record Create(
            @NotNull @RequiredLanguages @NoBlankTranslations Translated<String> label,
            String iconKey,
            List<RouteRule> routes,
            int sortOrder,
            String createdBy) {
    }

    record Update(
            @NotNull UUID id,
            @RequiredLanguages @NoBlankTranslations Translated<String> label,
            String iconKey,
            List<RouteRule> routes,
            Integer sortOrder,
            Boolean active) {
    }
}
