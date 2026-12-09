package com.tarasantoniuk.finance.inventory.report.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

/**
 * A lot is the receipt document that brought the goods in; the label names it.
 */
@Schema(description = "Lot: the receipt document that brought the goods in. Supplier is null when the receipt had none")
public record StockLot(Long id,
                       String label,
                       LocalDateTime receivedAt,
                       String documentType,
                       Long documentId,
                       StockSupplier supplier) {
}
