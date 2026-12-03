package com.tarasantoniuk.finance.inventory.report.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Movement totals of one lot in one warehouse: before the period, received in it and issued in it.
 * Issued amounts are positive.
 */
public record StockTotalsRow(Long warehouseId,
                             String warehouseCode,
                             String warehouseName,
                             Long itemId,
                             String itemCode,
                             String itemName,
                             String unitCode,
                             Long lotId,
                             String lotLabel,
                             LocalDateTime lotDateTime,
                             BigDecimal openingQuantity,
                             BigDecimal openingCost,
                             BigDecimal receiptQuantity,
                             BigDecimal receiptCost,
                             BigDecimal issueQuantity,
                             BigDecimal issueCost) {
}
