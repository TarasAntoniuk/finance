package com.tarasantoniuk.finance.inventory.transfer.dto;

import com.tarasantoniuk.finance.common.document.enums.DocumentStatus;

import java.math.BigDecimal;
import java.time.LocalDate;

public record StockTransferSummary(
        Long id,
        Long organizationId,
        Long sourceWarehouseId,
        String sourceWarehouseName,
        Long targetWarehouseId,
        String targetWarehouseName,
        LocalDate transferDate,
        String note,
        DocumentStatus status
) {
}
