package com.tarasantoniuk.finance.inventory.stock.model;

import java.util.List;

/**
 * Goods a draft document holds in a warehouse until it is posted. Several lines of one item make one
 * reservation.
 */
public record StockReservation(Long organizationId,
                               Long warehouseId,
                               StockDocumentRef document,
                               List<StockIssueLine> lines) {
}
