package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import com.example.demo.getyourguide.internal.domain.product.PickupGroup;
import java.util.UUID;

/** Shared creation inputs. Null text means no override; an empty Translated explicitly clears copied text. */
public interface ProductCreation {
    enum Mode { EMPTY, FROM_EXCURSION, FROM_EXCURSIONS }
    record CopySelection(boolean title, boolean description, List<UUID> mediaIds) {
        public CopySelection { mediaIds = mediaIds == null ? List.of() : List.copyOf(mediaIds); }
        public static CopySelection none() { return new CopySelection(false, false, List.of()); }
    }
    record ContentOverrides(Translated<String> title, Translated<String> description) {}
    /** areaId selects a single pickup; pickupGroup selects several. Both null selects the meeting point.
     * Group amounts and rules are always resolved by the backend, never supplied by the client. */
    record OptionInput(UUID excursionId, UUID areaId, Translated<String> title, Translated<String> description,
                       PickupGroupInput pickupGroup) {
        public OptionInput(UUID excursionId, UUID areaId, Translated<String> title, Translated<String> description) {
            this(excursionId, areaId, title, description, null);
        }
    }
    record PickupGroupInput(List<UUID> areaIds, PickupGroup.PricingPolicy pricingPolicy) {
        public PickupGroupInput { areaIds = areaIds == null ? List.of() : List.copyOf(areaIds); }
    }
    record Draft(Mode mode, UUID sourceExcursionId, CopySelection copy, ContentOverrides content,
                 List<OptionInput> options) {
        public Draft {
            copy = copy == null ? CopySelection.none() : copy;
            content = content == null ? new ContentOverrides(null, null) : content;
            options = options == null ? List.of() : List.copyOf(options);
        }
    }
}

