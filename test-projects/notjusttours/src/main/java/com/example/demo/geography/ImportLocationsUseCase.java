package com.example.demo.geography;

import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.UUID;

/**
 * Bulk-import API for {@code Location} aggregates under a single area (typically fed by an uploaded
 * spreadsheet). Each row is imported independently: a row that violates a domain rule (a missing English
 * name, a slug already used within the area or earlier in the same batch, or invalid coordinates) is
 * <em>skipped and reported</em> rather than aborting the whole import. The English name drives the
 * auto-generated slug.
 *
 * <p>The import is capped at 1000 rows per call (A5) — each created row writes a location insert plus an
 * event-publication row in one transaction, so the batch size must stay bounded; a larger sheet is rejected
 * outright (400). Split bigger imports into multiple uploads.
 */
public interface ImportLocationsUseCase {

    /** Import the given rows under {@code areaId}; returns a per-row report (created / skipped). */
    Result importLocations(Command command);

    record Command(UUID areaId, List<Row> rows, String createdBy) {
    }

    /**
     * One structurally-valid row to import: a translated name (English required for the slug), a
     * {@link LocationType}, and optional coordinates / address / phone. {@code rowNumber} is the 1-based
     * spreadsheet row it came from, echoed back in the {@link Outcome} so the admin can find it.
     */
    record Row(int rowNumber, Translated<String> name, LocationType type,
               Double latitude, Double longitude, String address, String phone) {
    }

    /** The import report: how many rows were created / skipped, and the per-row detail. */
    record Result(int created, int skipped, List<Outcome> outcomes) {
    }

    /** The fate of a single row. {@code locationId}/{@code slug} are set on {@link Status#CREATED}; {@code reason} on {@link Status#SKIPPED}. */
    record Outcome(int row, Status status, UUID locationId, String slug, String reason) {

        public static Outcome created(int row, UUID locationId, String slug) {
            return new Outcome(row, Status.CREATED, locationId, slug, null);
        }

        public static Outcome skipped(int row, String reason) {
            return new Outcome(row, Status.SKIPPED, null, null, reason);
        }
    }

    enum Status {
        CREATED,
        SKIPPED
    }
}
