package com.tarasantoniuk.finance.inventory.report.dto;

import io.swagger.v3.oas.annotations.Parameter;

/**
 * What every stock report can be narrowed to. All fields are optional.
 */
public record StockFilter(
        @Parameter(description = "Required for ADMIN; other users always get their own organization")
        Long organizationId,
        Long warehouseId,
        Long itemId,
        @Parameter(description = "One lot")
        Long lotId,
        @Parameter(description = "Lots received from this supplier")
        Long supplierId) {
}
