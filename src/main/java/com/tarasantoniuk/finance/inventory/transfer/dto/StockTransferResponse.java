package com.tarasantoniuk.finance.inventory.transfer.dto;

import com.tarasantoniuk.finance.common.document.enums.DocumentStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record StockTransferResponse(
        Long id,
        Long organizationId,
        Long sourceWarehouseId,
        String sourceWarehouseCode,
        String sourceWarehouseName,
        Long targetWarehouseId,
        String targetWarehouseCode,
        String targetWarehouseName,
        LocalDate transferDate,
        LocalDateTime postingDateTime,
        String note,
        DocumentStatus status,
        LocalDateTime postedAt,
        @Schema(description = "Cost moved, in the accounting currency; null for a draft")
        BigDecimal totalCost,
        List<StockTransferLineResponse> lines
) {
}
