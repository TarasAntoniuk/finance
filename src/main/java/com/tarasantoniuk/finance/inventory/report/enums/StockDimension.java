package com.tarasantoniuk.finance.inventory.report.enums;

/**
 * What a stock report groups by. A lot belongs to one item, so grouping by lot keeps the item too.
 */
public enum StockDimension {
    WAREHOUSE,
    ITEM,
    LOT
}
