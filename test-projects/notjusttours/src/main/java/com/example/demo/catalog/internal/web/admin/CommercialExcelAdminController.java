package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.internal.queries.CommercialsQueries;
import com.example.demo.catalog.internal.queries.views.PriceRow;
import com.example.demo.catalog.internal.queries.views.ScheduleRow;
import com.example.demo.catalog.internal.queries.views.StopSaleRow;
import com.example.demo.shared.web.ExcelWriter;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Excel exports of one excursion's commercials ({@code …/commercials/export/*}; ROLE_ADMIN) — the price list,
 * schedules and stop-sales as flat sheets over the same queries the sub-tabs read, via the shared
 * {@link ExcelWriter}. Export only, deliberately: commercials import would bypass the immutable
 * replace-workflow, so changes enter through the UI (or the bulk endpoints), never through a spreadsheet.
 * {@code active=false} exports the full history instead of the currently-live set.
 */
@RestController
@RequestMapping("/api/admin/excursions/{excursionId}/commercials/export")
class CommercialExcelAdminController {

    /** One export reads everything — the per-excursion row counts are small by construction. */
    private static final PageRequest ALL = PageRequest.of(0, 10_000);

    private final CommercialsQueries queries;

    CommercialExcelAdminController(CommercialsQueries queries) {
        this.queries = queries;
    }

    @GetMapping("/price-rules")
    ResponseEntity<byte[]> priceRules(@PathVariable UUID excursionId,
            @RequestParam(defaultValue = "true") boolean active) {
        List<PriceRow> rows = queries.prices(excursionId, active ? true : null, ALL).getContent();
        byte[] sheet = ExcelWriter.sheet("Price rules", rows, List.of(
                ExcelWriter.col("Rule id", PriceRow::id),
                ExcelWriter.col("Status", PriceRow::status),
                ExcelWriter.col("Per person", r -> r.pricePerPerson() == null ? null : r.pricePerPerson().amount()),
                ExcelWriter.col("Currency", r -> r.pricePerPerson() == null ? null : r.pricePerPerson().currency()),
                ExcelWriter.col("Brackets", CommercialExcelAdminController::brackets),
                ExcelWriter.col("Departures from", PriceRow::departureFrom),
                ExcelWriter.col("Departures till", PriceRow::departureTill),
                ExcelWriter.col("Booking from", PriceRow::bookingFrom),
                ExcelWriter.col("Booking till", PriceRow::bookingTill),
                ExcelWriter.col("Start times", r -> joined(r.startTimes())),
                ExcelWriter.col("Priority", PriceRow::priority),
                ExcelWriter.col("Created", PriceRow::createdAt),
                ExcelWriter.col("Created by", PriceRow::createdBy),
                ExcelWriter.col("Retired", PriceRow::deactivatedAt)));
        return ExcelWriter.download("price-rules-" + excursionId + ".xlsx", sheet);
    }

    @GetMapping("/schedules")
    ResponseEntity<byte[]> schedules(@PathVariable UUID excursionId,
            @RequestParam(defaultValue = "true") boolean active) {
        List<ScheduleRow> rows = queries.schedules(excursionId, active ? true : null, ALL).getContent();
        byte[] sheet = ExcelWriter.sheet("Schedules", rows, List.of(
                ExcelWriter.col("Schedule id", ScheduleRow::id),
                ExcelWriter.col("Status", ScheduleRow::status),
                ExcelWriter.col("Pattern", ScheduleRow::patternKind),
                ExcelWriter.col("Weekdays", r -> joined(r.weekdays())),
                ExcelWriter.col("Interval days", ScheduleRow::interval),
                ExcelWriter.col("Explicit dates", r -> joined(r.explicitDates())),
                ExcelWriter.col("Season from", ScheduleRow::seasonFrom),
                ExcelWriter.col("Season until", ScheduleRow::seasonUntil),
                ExcelWriter.col("Start times", r -> joined(r.startTimes())),
                ExcelWriter.col("Capacity", ScheduleRow::capacityKind),
                ExcelWriter.col("Seats", ScheduleRow::seats),
                ExcelWriter.col("Lead hours", ScheduleRow::leadHours),
                ExcelWriter.col("Horizon days", ScheduleRow::horizonDays),
                ExcelWriter.col("Created", ScheduleRow::createdAt),
                ExcelWriter.col("Retired", ScheduleRow::deactivatedAt)));
        return ExcelWriter.download("schedules-" + excursionId + ".xlsx", sheet);
    }

    @GetMapping("/stop-sales")
    ResponseEntity<byte[]> stopSales(@PathVariable UUID excursionId,
            @RequestParam(defaultValue = "true") boolean active) {
        List<StopSaleRow> rows = queries.stopSales(excursionId, active ? true : null, ALL).getContent();
        byte[] sheet = ExcelWriter.sheet("Stop-sales", rows, List.of(
                ExcelWriter.col("Stop-sale id", StopSaleRow::id),
                ExcelWriter.col("Status", StopSaleRow::status),
                ExcelWriter.col("Reason", StopSaleRow::reason),
                ExcelWriter.col("Periods", r -> r.periods().stream()
                        .map(p -> p.from() + ".." + p.to()
                                + (p.startTimes() == null || p.startTimes().isEmpty()
                                        ? "" : " @" + joined(p.startTimes())))
                        .collect(Collectors.joining("; "))),
                ExcelWriter.col("Created", StopSaleRow::createdAt),
                ExcelWriter.col("Lifted", StopSaleRow::deactivatedAt)));
        return ExcelWriter.download("stop-sales-" + excursionId + ".xlsx", sheet);
    }

    private static String brackets(PriceRow row) {
        if (row.brackets() == null || row.brackets().isEmpty()) {
            return null;
        }
        return row.brackets().stream()
                .map(b -> b.paxFrom() + (b.paxTo() == null ? "+" : "-" + b.paxTo()) + ": " + b.basePrice()
                        + (b.pricePerPerson() != null && !b.pricePerPerson().isZero()
                                ? " +" + b.pricePerPerson() + "/pax" : ""))
                .collect(Collectors.joining("; "));
    }

    private static String joined(List<?> values) {
        return values == null || values.isEmpty()
                ? null : values.stream().map(String::valueOf).collect(Collectors.joining(", "));
    }
}
