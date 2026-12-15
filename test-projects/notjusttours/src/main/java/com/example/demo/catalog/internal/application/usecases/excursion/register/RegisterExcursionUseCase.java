package com.example.demo.catalog.internal.application.usecases.excursion.register;

import com.example.demo.catalog.internal.application.ExcursionReferenceValidator;
import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionBuilder;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.Slug;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.media.MediaItem;
import com.example.demo.language.Language;
import com.example.demo.media.MediaType;
import com.example.demo.media.UploadMediaUseCase;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Registers a new (draft) excursion from a {@link RegisterExcursionCommand}: derive the slug from the English
 * title, reject it if an excursion with that slug already exists, upload the media parts (owned by the new
 * excursion's id), assemble the aggregate through the {@link ExcursionBuilder}, persist it, and return the
 * slug. Runs in one transaction; any {@link ExcursionException} is returned as a failure.
 */
@UseCase
public class RegisterExcursionUseCase extends ExcursionUseCase<RegisterExcursionCommand, String> {

    /** Owner type recorded on media uploaded for an excursion. */
    private static final String MEDIA_ENTITY_TYPE = "excursion";

    private final UploadMediaUseCase uploadMedia;
    private final ExcursionReferenceValidator references;

    public RegisterExcursionUseCase(
            ExcursionRepository repo, UploadMediaUseCase uploadMedia, ExcursionReferenceValidator references) {
        super(repo);
        this.uploadMedia = uploadMedia;
        this.references = references;
    }

    @Override
    @Transactional
    public Result<String, ExcursionException> execute(RegisterExcursionCommand command) {
        return attempt(() -> {
            // 1. Derive the slug from the (required) English title.
            String englishTitle = command.title().getExact(Language.ENGLISH)
                    .orElseThrow(ExcursionException.EnglishTitleRequired::new);
            Slug slug = Slug.from(englishTitle);

            // 2. Reject if an excursion with that slug already exists.
            if (existsBySlug(slug.value())) {
                // Thrown, not returned: a returned failure would skip attempt()'s rollback. That matters most in
                // this use case — step 4 uploads media rows owned by a pre-allocated excursion id, so a failure
                // after them (build() can still throw on VO validation) used to commit media owned by an
                // excursion that was never created.
                throw new ExcursionException.SlugAlreadyExists(slug.value());
            }

            // 3. Validate every external reference (supplier, city, transfer areas, excursionref) exists and is
            //    active — before uploading media, so a bad reference fails fast without side effects.
            references.validateSupplier(command.supplierId());
            references.validateCity(command.cityId());
            references.validateAreaTransfers(command.transferAreas());
            references.validateClassification(command.categories(), command.tags(),
                    command.infoItems(), command.reviewPoints(), command.bookingFields());

            // 4. Pre-allocate the excursion id, upload its media parts (owned by that id), build and persist.
            UUID excursionId = UUID.randomUUID();
            UploadedMedia media = uploadMedia(excursionId, command);
            Excursion excursion = build(command, excursionId, media);
            save(excursion);
            return Result.success(slug.value());
        });
    }

    private Excursion build(RegisterExcursionCommand command, UUID excursionId, UploadedMedia media) {
        ExcursionBuilder builder = Excursion.builder(
                        command.title(),
                        command.type(),
                        command.transferRequirement(),
                        SupplierInfo.of(command.supplierId()),
                        command.currency())
                .id(excursionId)
                .shortDescription(command.shortDescription())
                .longDescription(command.longDescription())
                .meetingPoint(command.meetingPointDescription(), command.meetingPointAddress())
                .highlights(command.highlights())
                .itinerary(command.itinerary())
                .city(command.cityId())
                .supplierExcursionName(command.supplierExcursionName())
                .areaTransfers(command.transferAreas())
                .paxRange(command.paxRange())
                .duration(command.duration())
                .childAdmission(command.childAdmission())
                .cancellationPolicy(command.cancellationPolicy())
                .childrenPolicies(command.childrenPolicies())
                .categories(command.categories())
                .tags(command.tags())
                .infoItems(command.infoItems())
                .reviewPoints(command.reviewPoints())
                .bookingFields(command.bookingFields())
                // null leaves the aggregate's default: amendable up to 24 hours before the start
                .bookingFieldAmendment(command.bookingFieldAmendment())
                .guideLanguages(command.guideLanguages())
                .coverImage(media.coverImageId())
                .galleryImages(media.galleryImages())
                .videos(media.videos())
                .createdBy(command.createdBy(), command.createdByRole());
        if (command.limited() != null) {
            builder.limited(command.limited());
        }
        return builder.build();
    }

    // ── Media upload ────────────────────────────────────────────────────────────────────────────────

    /** Upload the command's media parts synchronously (owned by {@code excursionId}) into resolved media ids. */
    private UploadedMedia uploadMedia(UUID excursionId, RegisterExcursionCommand command) {
        UUID coverImageId = isPresent(command.coverImage())
                ? upload(excursionId, command.coverImage(), MediaType.IMAGE)
                : null;
        return new UploadedMedia(
                coverImageId,
                uploadItems(excursionId, command.galleryImages(), MediaType.IMAGE),
                uploadItems(excursionId, command.videos(), MediaType.VIDEO));
    }

    /** Upload a list of media parts into ordered {@link MediaItem}s (priority = list position); null when none. */
    private List<MediaItem> uploadItems(UUID excursionId, List<MultipartFile> files, MediaType type) {
        if (files == null || files.isEmpty()) {
            return null;
        }
        List<MediaItem> items = new ArrayList<>();
        int priority = 0;
        for (MultipartFile file : files) {
            if (isPresent(file)) {
                items.add(new MediaItem(upload(excursionId, file, type), priority++));
            }
        }
        return items.isEmpty() ? null : items;
    }

    /** Upload one media file owned by {@code excursionId}; returns the new media id. */
    private UUID upload(UUID excursionId, MultipartFile file, MediaType type) {
        return uploadMedia.execute(UploadMediaUseCase.Command.builder()
                .entityType(MEDIA_ENTITY_TYPE)
                .entityId(excursionId.toString())
                .type(type)
                .access(UploadMediaUseCase.MediaAccessInput.publicAccess())
                .file(file)
                .build()).mediaId();
    }

    private static boolean isPresent(MultipartFile file) {
        return file != null && !file.isEmpty();
    }

    /** The media ids resolved from the uploaded parts, ready for the builder. */
    private record UploadedMedia(UUID coverImageId, List<MediaItem> galleryImages, List<MediaItem> videos) {
    }
}