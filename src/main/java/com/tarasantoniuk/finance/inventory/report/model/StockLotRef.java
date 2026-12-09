package com.tarasantoniuk.finance.inventory.report.model;

import com.tarasantoniuk.finance.inventory.report.dto.StockItem;
import com.tarasantoniuk.finance.inventory.report.dto.StockLot;
import com.tarasantoniuk.finance.inventory.report.dto.StockSupplier;
import com.tarasantoniuk.finance.inventory.report.dto.StockWarehouse;

import java.time.LocalDateTime;

/**
 * Warehouse, item and lot of a report row, as read from the database.
 */
public record StockLotRef(Long warehouseId,
                          String warehouseCode,
                          String warehouseName,
                          Long itemId,
                          String itemCode,
                          String itemName,
                          String unitCode,
                          Long lotId,
                          String lotLabel,
                          LocalDateTime lotDateTime,
                          String lotDocumentType,
                          Long lotDocumentId,
                          Long supplierId,
                          String supplierName) {

    public StockWarehouse warehouse() {
        return new StockWarehouse(warehouseId, warehouseCode, warehouseName);
    }

    public StockItem item() {
        return new StockItem(itemId, itemCode, itemName, unitCode);
    }

    public StockLot lot() {
        StockSupplier supplier = supplierId != null ? new StockSupplier(supplierId, supplierName) : null;
        return new StockLot(lotId, lotLabel, lotDateTime, lotDocumentType, lotDocumentId, supplier);
    }
}
