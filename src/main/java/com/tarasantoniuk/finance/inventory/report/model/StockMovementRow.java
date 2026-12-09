package com.tarasantoniuk.finance.inventory.report.model;

import com.tarasantoniuk.finance.inventory.stock.enums.MovementDirection;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * One stock movement with its warehouse, item and lot. Quantity and cost are signed: positive in,
 * negative out.
 */
public record StockMovementRow(StockLotRef ref,
                               Long id,
                               LocalDateTime dateTime,
                               MovementDirection direction,
                               String documentType,
                               Long documentId,
                               String documentLabel,
                               Long stornoOfId,
                               BigDecimal quantity,
                               BigDecimal cost) {

    /**
     * The flat shape a JPQL constructor expression can fill.
     */
    public StockMovementRow(Long warehouseId, String warehouseCode, String warehouseName,
                            Long itemId, String itemCode, String itemName, String unitCode,
                            Long lotId, String lotLabel, LocalDateTime lotDateTime,
                            String lotDocumentType, Long lotDocumentId, Long supplierId, String supplierName,
                            Long id, LocalDateTime dateTime, MovementDirection direction,
                            String documentType, Long documentId, String documentLabel, Long stornoOfId,
                            BigDecimal quantity, BigDecimal cost) {
        this(new StockLotRef(warehouseId, warehouseCode, warehouseName, itemId, itemCode, itemName, unitCode,
                        lotId, lotLabel, lotDateTime, lotDocumentType, lotDocumentId, supplierId, supplierName),
                id, dateTime, direction, documentType, documentId, documentLabel, stornoOfId, quantity, cost);
    }
}
