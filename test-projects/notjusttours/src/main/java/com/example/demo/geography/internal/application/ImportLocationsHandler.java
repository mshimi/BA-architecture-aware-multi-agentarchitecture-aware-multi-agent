package com.example.demo.geography.internal.application;

import com.example.demo.geography.GeographyException;
import com.example.demo.geography.ImportLocationsUseCase;
import com.example.demo.shared.domain.Slugs;
import com.example.demo.geography.internal.domain.area.AreaRepository;
import com.example.demo.geography.internal.domain.location.Location;
import com.example.demo.geography.internal.domain.location.LocationRepository;
import com.example.demo.language.Language;
import com.example.demo.shared.annotations.UseCase;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Write handler for {@link ImportLocationsUseCase}. The whole import runs in a single transaction, but each
 * row is evaluated on its own: a domain-rule violation skips just that row (recorded in the report) instead
 * of failing the batch. Slugs are de-duplicated up front — against the area's existing locations and against
 * rows already created earlier in this same batch — so no unique-constraint violation can occur.
 */
@UseCase
class ImportLocationsHandler implements ImportLocationsUseCase {

    /**
     * Hard ceiling per import (A5): every created row writes a location insert plus an
     * {@code event_publication} row (the transfers module subscribes to the event supertype), all in one
     * transaction — an unbounded sheet is the module's most realistic way to fall over.
     */
    static final int MAX_ROWS = 1_000;

    private final LocationRepository locations;
    private final AreaRepository areas;

    ImportLocationsHandler(LocationRepository locations, AreaRepository areas) {
        this.locations = locations;
        this.areas = areas;
    }

    @Override
    @Transactional
    public Result importLocations(Command command) {
        if (command.rows().size() > MAX_ROWS) {
            throw new IllegalArgumentException(
                    "too many rows: " + command.rows().size() + " (the import is capped at " + MAX_ROWS + ")");
        }
        if (areas.findById(command.areaId()).isEmpty()) {
            throw new GeographyException.AreaNotFound(command.areaId());
        }

        List<Outcome> outcomes = new ArrayList<>();
        Set<String> slugsInBatch = new HashSet<>();
        int created = 0;
        int skipped = 0;

        for (Row row : command.rows()) {
            String english = row.name() == null ? null : row.name().getExact(Language.ENGLISH).orElse(null);
            if (english == null || english.isBlank()) {
                outcomes.add(Outcome.skipped(row.rowNumber(), "missing English name"));
                skipped++;
                continue;
            }

            String slug = Slugs.from(english);
            if (slug.isBlank()) {
                outcomes.add(Outcome.skipped(row.rowNumber(), "English name does not yield a valid slug"));
                skipped++;
                continue;
            }
            if (!slugsInBatch.add(slug) || locations.existsByAreaIdAndSlug(command.areaId(), slug)) {
                outcomes.add(Outcome.skipped(row.rowNumber(), "duplicate slug '" + slug + "'"));
                skipped++;
                continue;
            }

            // A3: the public contract promises "a bad row is skipped, not fatal" — hold it for non-web
            // callers too, whose rows have not been pre-validated by the xlsx parser.
            try {
                Location location = Location.add(command.areaId(), row.name(), row.type(), slug,
                        row.latitude(), row.longitude(), row.address(), row.phone(), command.createdBy());
                UUID id = locations.save(location).id();
                outcomes.add(Outcome.created(row.rowNumber(), id, slug));
                created++;
            } catch (IllegalArgumentException | NullPointerException invalidRow) {
                slugsInBatch.remove(slug); // the slug was never taken — a corrected retry row may use it
                outcomes.add(Outcome.skipped(row.rowNumber(), invalidRow.getMessage()));
                skipped++;
            }
        }

        return new Result(created, skipped, outcomes);
    }
}
