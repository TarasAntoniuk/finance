package com.tarasantoniuk.finance.inventory.stock.model;

import java.time.LocalDateTime;
import java.util.List;

/**
 * An issue document as stock sees it: goods leave the warehouse at the document's date.
 */
public record StockIssue(Long organizationId,
                         Long warehouseId,
                         StockDocumentRef document,
                         LocalDateTime dateTime,
                         List<StockIssueLine> lines) {
}
