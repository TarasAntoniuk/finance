package com.tarasantoniuk.finance.purchase.purchaseorder.dto;

import com.tarasantoniuk.finance.core.item.enums.VatCategory;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PurchaseOrderLineResponse(
        Long id,
        int lineNumber,
        Long itemId,
        String itemCode,
        String itemName,
        boolean goods,
        String description,
        BigDecimal quantity,
        String unitCode,
        BigDecimal unitPriceNet,
        BigDecimal lineNet,
        VatCategory vatCategory,
        BigDecimal vatRate,
        @Schema(description = "The line's own delivery date; null when it takes the order's")
        LocalDate deliveryDate,
        @Schema(description = "The line's own warehouse; null when it takes the order's")
        Long warehouseId,
        @Schema(description = "When the line is expected: its own date or the order's")
        LocalDate expectedOn,
        @Schema(description = "Where the line is expected: its own warehouse or the order's")
        Long expectedWarehouseId,
        String expectedWarehouseCode,
        String expectedWarehouseName,
        @Schema(description = "Received by posted purchase invoices")
        BigDecimal receivedQuantity,
        @Schema(description = "Ordered and not received yet")
        BigDecimal remainingQuantity
) {
}
