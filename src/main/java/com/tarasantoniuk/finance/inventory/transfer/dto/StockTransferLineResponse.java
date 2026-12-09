package com.tarasantoniuk.finance.inventory.transfer.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

public record StockTransferLineResponse(
        int lineNumber,
        Long itemId,
        String itemCode,
        String itemName,
        String unitCode,
        @Schema(description = "Null when the line moves the oldest lots first")
        Long lotId,
        String lotLabel,
        BigDecimal quantity,
        @Schema(description = "Cost moved, in the accounting currency; null for a draft")
        BigDecimal cost
) {
}
