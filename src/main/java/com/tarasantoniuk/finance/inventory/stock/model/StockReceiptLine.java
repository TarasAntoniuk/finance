package com.tarasantoniuk.finance.inventory.stock.model;

import java.math.BigDecimal;

/**
 * Goods received: quantity in the item's unit and cost in the accounting currency, without VAT.
 */
public record StockReceiptLine(Long itemId, BigDecimal quantity, BigDecimal cost) {
}
