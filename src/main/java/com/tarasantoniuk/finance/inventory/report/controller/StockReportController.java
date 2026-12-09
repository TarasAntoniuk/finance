package com.tarasantoniuk.finance.inventory.report.controller;

import com.tarasantoniuk.finance.common.csv.CsvWriter;
import com.tarasantoniuk.finance.inventory.report.dto.StockBalanceReport;
import com.tarasantoniuk.finance.inventory.report.dto.StockFilter;
import com.tarasantoniuk.finance.inventory.report.dto.StockMovementReport;
import com.tarasantoniuk.finance.inventory.report.dto.StockTurnoverReport;
import com.tarasantoniuk.finance.inventory.report.enums.StockDimension;
import com.tarasantoniuk.finance.inventory.report.model.StockPeriod;
import com.tarasantoniuk.finance.inventory.report.service.StockMovementReportService;
import com.tarasantoniuk.finance.inventory.report.service.StockReportCsv;
import com.tarasantoniuk.finance.inventory.report.service.StockReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/inventory/reports")
@Tag(name = "Inventory - Reports", description = "Stock balances, turnovers and movements by warehouse, item and lot")
public class StockReportController {

    private static final String GROUP_BY_DESCRIPTION =
            "Dimensions to keep: WAREHOUSE, ITEM, LOT. Default all; LOT keeps ITEM too";
    private static final String DATE_DESCRIPTION = "Default: today";
    private static final String CSV_DESCRIPTION = "The same report as a CSV file (UTF-8 with BOM), one row per line and a total";
    private static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final StockReportService reportService;
    private final StockMovementReportService movementReportService;

    public StockReportController(StockReportService reportService, StockMovementReportService movementReportService) {
        this.reportService = reportService;
        this.movementReportService = movementReportService;
    }

    @GetMapping("/balances")
    @Operation(summary = "Stock balances at the end of a date",
            description = "Quantity, unit cost and cost (accounting currency, without VAT) per group, and quantity per unit. Groups with nothing left are omitted.")
    public ResponseEntity<StockBalanceReport> getBalances(
            @Parameter(description = DATE_DESCRIPTION)
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @ParameterObject StockFilter filter,
            @Parameter(description = GROUP_BY_DESCRIPTION) @RequestParam(required = false) List<StockDimension> groupBy) {
        return ResponseEntity.ok(reportService.balances(dateOrToday(date), filter, groupBy));
    }

    @GetMapping(value = "/balances.csv", produces = CsvWriter.MEDIA_TYPE)
    @Operation(summary = "Stock balances as CSV", description = CSV_DESCRIPTION)
    public ResponseEntity<byte[]> exportBalances(
            @Parameter(description = DATE_DESCRIPTION)
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @ParameterObject StockFilter filter,
            @Parameter(description = GROUP_BY_DESCRIPTION) @RequestParam(required = false) List<StockDimension> groupBy) {
        LocalDate reportDate = dateOrToday(date);
        return csv("stock-balances-" + reportDate,
                StockReportCsv.balances(reportService.balances(reportDate, filter, groupBy)));
    }

    @GetMapping("/turnovers")
    @Operation(summary = "Stock turnovers for a period",
            description = "Opening, received, issued and closing quantity and cost per group, and quantities per unit; both dates inclusive. Groups without balance or movement are omitted.")
    public ResponseEntity<StockTurnoverReport> getTurnovers(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @ParameterObject StockFilter filter,
            @Parameter(description = GROUP_BY_DESCRIPTION) @RequestParam(required = false) List<StockDimension> groupBy) {
        return ResponseEntity.ok(reportService.turnovers(new StockPeriod(from, to), filter, groupBy));
    }

    @GetMapping(value = "/turnovers.csv", produces = CsvWriter.MEDIA_TYPE)
    @Operation(summary = "Stock turnovers as CSV", description = CSV_DESCRIPTION)
    public ResponseEntity<byte[]> exportTurnovers(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @ParameterObject StockFilter filter,
            @Parameter(description = GROUP_BY_DESCRIPTION) @RequestParam(required = false) List<StockDimension> groupBy) {
        return csv("stock-turnovers-" + from + "-" + to,
                StockReportCsv.turnovers(reportService.turnovers(new StockPeriod(from, to), filter, groupBy)));
    }

    @GetMapping("/movements")
    @Operation(summary = "Stock movements for a period",
            description = "Every receipt, issue and storno of the period, oldest first, with its document and what is left of its lot in its warehouse afterwards; both dates inclusive.")
    public ResponseEntity<StockMovementReport> getMovements(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @ParameterObject StockFilter filter) {
        return ResponseEntity.ok(movementReportService.movements(new StockPeriod(from, to), filter));
    }

    @GetMapping(value = "/movements.csv", produces = CsvWriter.MEDIA_TYPE)
    @Operation(summary = "Stock movements as CSV", description = CSV_DESCRIPTION)
    public ResponseEntity<byte[]> exportMovements(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @ParameterObject StockFilter filter) {
        return csv("stock-movements-" + from + "-" + to,
                StockReportCsv.movements(movementReportService.movements(new StockPeriod(from, to), filter)));
    }

    private static LocalDate dateOrToday(LocalDate date) {
        return date != null ? date : LocalDate.now();
    }

    private static ResponseEntity<byte[]> csv(String name, byte[] content) {
        return ResponseEntity.ok()
                .contentType(CSV)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(name + ".csv").build().toString())
                .body(content);
    }
}
