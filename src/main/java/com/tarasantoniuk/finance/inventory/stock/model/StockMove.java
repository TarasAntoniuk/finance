package com.tarasantoniuk.finance.inventory.stock.model;

import java.time.LocalDateTime;
import java.util.List;

/**
 * A transfer as stock sees it: lots leave one warehouse and arrive in another of the same organization at
 * the document's date, at the cost they carry.
 *
 * @param label how reports name the document; cut to {@link StockLabels#MAX_LENGTH}
 */
public record StockMove(Long organizationId,
                        Long sourceWarehouseId,
                        Long targetWarehouseId,
                        StockDocumentRef document,
                        LocalDateTime dateTime,
                        String label,
                        List<StockMoveLine> lines) {

    public StockMove {
        label = StockLabels.fit(label);
        lines = List.copyOf(lines);
    }
}
