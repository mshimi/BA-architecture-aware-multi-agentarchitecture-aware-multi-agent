package com.example.demo.catalog.internal.application.usecases.excursion.register;

import com.example.demo.catalog.internal.domain.excursion.ChildAdmission;
import com.example.demo.catalog.internal.domain.excursion.CreatorRole;
import com.example.demo.catalog.internal.domain.excursion.Duration;
import com.example.demo.catalog.internal.domain.excursion.ExcursionBuilder.AreaTransferInput;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.PaxRange;
import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationPolicy;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.catalog.internal.domain.excursion.classification.BookingFieldAmendment;
import com.example.demo.catalog.internal.domain.excursion.classification.ExcursionRefAssignments.BookingFieldAssignment;
import com.example.demo.catalog.internal.domain.excursion.content.ItineraryStep;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.web.multipart.MultipartFile;

/**
 * Input for {@link RegisterExcursionUseCase} — the registration data mapped into domain-ready values, ready to
 * drive the {@code ExcursionBuilder}. Produced by the web layer's {@code toCommand(supplierId)}; the required
 * attributes (title, type, transfer requirement, currency, owning supplier/city, supplier's name) are always
 * present, the rest are optional (a {@code null} means "not supplied", so the aggregate default applies).
 */
public record RegisterExcursionCommand(
        UUID supplierId,
        Translated<String> title,
        Translated<String> shortDescription,
        Translated<String> longDescription,
        Translated<String> meetingPointDescription,
        String meetingPointAddress,
        List<Translated<String>> highlights,
        List<ItineraryStep.Texts> itinerary,
        UUID cityId,
        String supplierExcursionName,
        ExcursionType type,
        TransferRequirement transferRequirement,
        Currency currency,
        List<AreaTransferInput> transferAreas,
        PaxRange paxRange,
        Duration duration,
        ChildAdmission childAdmission,
        CancellationPolicy cancellationPolicy,
        List<ChildrenPolicy> childrenPolicies,
        Set<UUID> categories,
        Set<UUID> tags,
        Set<UUID> infoItems,
        Set<UUID> reviewPoints,
        List<BookingFieldAssignment> bookingFields,
        /** Booking-field amendment rule; null applies the default (allowed, 24 hours before the start). */
        BookingFieldAmendment bookingFieldAmendment,
        List<MultipartFile> galleryImages,
        List<MultipartFile> videos,
        MultipartFile coverImage,
        Boolean limited,
        Set<Language> guideLanguages,
        String createdBy,
        CreatorRole createdByRole) {
}