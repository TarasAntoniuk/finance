package com.tarasantoniuk.finance.inventory.report.model;

import java.math.BigDecimal;

/**
 * A quantity of an item in a warehouse: on hand or reserved.
 */
public record StockQuantityRow(Long warehouseId,
                               String warehouseCode,
                               String warehouseName,
                               Long itemId,
                               String itemCode,
                               String itemName,
                               String unitCode,
                               BigDecimal quantity) {
}
