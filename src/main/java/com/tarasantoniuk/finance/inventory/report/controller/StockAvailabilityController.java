package com.tarasantoniuk.finance.inventory.report.controller;

import com.tarasantoniuk.finance.inventory.report.dto.StockAvailabilityLine;
import com.tarasantoniuk.finance.inventory.report.service.StockAvailabilityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/inventory/stock")
@Tag(name = "Inventory - Stock", description = "Current on-hand, reserved and free stock")
public class StockAvailabilityController {

    private final StockAvailabilityService availabilityService;

    public StockAvailabilityController(StockAvailabilityService availabilityService) {
        this.availabilityService = availabilityService;
    }

    @GetMapping
    @Operation(summary = "Current stock per warehouse and item",
            description = "On hand, reserved by draft documents, and free = on hand - reserved. Sorted by warehouse and item code.")
    public ResponseEntity<List<StockAvailabilityLine>> getAvailability(
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) Long itemId,
            @Parameter(description = "Required for ADMIN; other users always get their own organization")
            @RequestParam(required = false) Long organizationId) {
        return ResponseEntity.ok(availabilityService.getAvailability(organizationId, warehouseId, itemId));
    }
}
