package com.tarasantoniuk.finance.inventory.report.controller;

import com.tarasantoniuk.finance.inventory.report.dto.StockBalanceReport;
import com.tarasantoniuk.finance.inventory.report.dto.StockTurnoverReport;
import com.tarasantoniuk.finance.inventory.report.enums.StockDimension;
import com.tarasantoniuk.finance.inventory.report.service.StockReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/inventory/reports")
@Tag(name = "Inventory - Reports", description = "Stock balances and turnovers by warehouse, item and lot")
public class StockReportController {

    private static final String GROUP_BY_DESCRIPTION =
            "Dimensions to keep: WAREHOUSE, ITEM, LOT. Default all; LOT keeps ITEM too";
    private static final String ORGANIZATION_DESCRIPTION =
            "Required for ADMIN; other users always get their own organization";

    private final StockReportService reportService;

    public StockReportController(StockReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/balances")
    @Operation(summary = "Stock balances at the end of a date",
            description = "Quantity and cost (accounting currency, without VAT) per group. Groups with nothing left are omitted.")
    public ResponseEntity<StockBalanceReport> getBalances(
            @Parameter(description = "Default: today")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) Long itemId,
            @Parameter(description = GROUP_BY_DESCRIPTION) @RequestParam(required = false) List<StockDimension> groupBy,
            @Parameter(description = ORGANIZATION_DESCRIPTION) @RequestParam(required = false) Long organizationId) {
        LocalDate reportDate = date != null ? date : LocalDate.now();
        return ResponseEntity.ok(reportService.balances(organizationId, reportDate, warehouseId, itemId, groupBy));
    }

    @GetMapping("/turnovers")
    @Operation(summary = "Stock turnovers for a period",
            description = "Opening, received, issued and closing quantity and cost per group; both dates inclusive. Groups without balance or movement are omitted.")
    public ResponseEntity<StockTurnoverReport> getTurnovers(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) Long itemId,
            @Parameter(description = GROUP_BY_DESCRIPTION) @RequestParam(required = false) List<StockDimension> groupBy,
            @Parameter(description = ORGANIZATION_DESCRIPTION) @RequestParam(required = false) Long organizationId) {
        return ResponseEntity.ok(reportService.turnovers(organizationId, from, to, warehouseId, itemId, groupBy));
    }
}
