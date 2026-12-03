package com.tarasantoniuk.finance.inventory.stock.enums;

/**
 * Whether a stock movement brings goods in or takes them out. A storno row keeps the direction of the
 * row it negates, so the turnovers of a reversed document net to zero.
 */
public enum MovementDirection {
    RECEIPT,
    ISSUE
}
