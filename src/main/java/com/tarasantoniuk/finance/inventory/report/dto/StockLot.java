package com.tarasantoniuk.finance.inventory.report.dto;

import java.time.LocalDateTime;

/**
 * A lot is the receipt document that brought the goods in; the label names it.
 */
public record StockLot(Long id, String label, LocalDateTime receivedAt) {
}
