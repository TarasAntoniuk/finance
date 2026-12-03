package com.tarasantoniuk.finance.inventory.stock.model;

import java.math.BigDecimal;

/**
 * Goods to take out, in the item's unit.
 */
public record StockIssueLine(Long itemId, BigDecimal quantity) {
}
