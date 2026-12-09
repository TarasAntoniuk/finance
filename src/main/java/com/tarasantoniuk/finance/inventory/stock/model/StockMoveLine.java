package com.tarasantoniuk.finance.inventory.stock.model;

import java.math.BigDecimal;

/**
 * Goods to move, in the item's unit.
 *
 * @param lotId the lot to take them from; null takes the oldest lots first
 */
public record StockMoveLine(Long itemId, Long lotId, BigDecimal quantity) {
}
