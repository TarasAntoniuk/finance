package com.tarasantoniuk.finance.inventory.stock.model;

import java.time.LocalDateTime;
import java.util.List;

/**
 * A receipt document as stock sees it. The document becomes the lot of every item it brings in.
 *
 * @param currencyId the currency the costs are in; must be the accounting currency
 * @param label      how reports name the lot, e.g. the supplier's invoice number and the supplier
 */
public record StockReceipt(Long organizationId,
                           Long warehouseId,
                           StockDocumentRef document,
                           LocalDateTime dateTime,
                           Long currencyId,
                           String label,
                           List<StockReceiptLine> lines) {
}
