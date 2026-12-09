package com.tarasantoniuk.finance.inventory.report.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Movement totals of one lot in one warehouse: before the period, received in it and issued in it.
 * Issued amounts are positive.
 */
public record StockTotalsRow(StockLotRef ref, StockAmounts amounts) {

    /**
     * The flat shape a JPQL constructor expression can fill.
     */
    public StockTotalsRow(Long warehouseId, String warehouseCode, String warehouseName,
                          Long itemId, String itemCode, String itemName, String unitCode,
                          Long lotId, String lotLabel, LocalDateTime lotDateTime,
                          String lotDocumentType, Long lotDocumentId, Long supplierId, String supplierName,
                          BigDecimal openingQuantity, BigDecimal openingCost,
                          BigDecimal receiptQuantity, BigDecimal receiptCost,
                          BigDecimal issueQuantity, BigDecimal issueCost) {
        this(new StockLotRef(warehouseId, warehouseCode, warehouseName, itemId, itemCode, itemName, unitCode,
                        lotId, lotLabel, lotDateTime, lotDocumentType, lotDocumentId, supplierId, supplierName),
                new StockAmounts(openingQuantity, openingCost, receiptQuantity, receiptCost, issueQuantity,
                        issueCost));
    }
}
