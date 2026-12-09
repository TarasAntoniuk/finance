package com.tarasantoniuk.finance.inventory.stock.model;

import java.time.LocalDateTime;
import java.util.List;

/**
 * An issue document as stock sees it: goods leave the warehouse at the document's date.
 *
 * @param label how reports name the document, e.g. its number and the customer; cut to
 *              {@link StockLabels#MAX_LENGTH}
 */
public record StockIssue(Long organizationId,
                         Long warehouseId,
                         StockDocumentRef document,
                         LocalDateTime dateTime,
                         String label,
                         List<StockIssueLine> lines) {

    public StockIssue {
        label = StockLabels.fit(label);
    }
}
