package com.tarasantoniuk.finance.inventory.report.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@Schema(description = "Stock turnover of one group; warehouse, item or lot is null when the report does not group by it. Issued amounts are positive")
public record StockTurnoverLine(StockWarehouse warehouse,
                                StockItem item,
                                StockLot lot,
                                BigDecimal openingQuantity,
                                BigDecimal openingCost,
                                BigDecimal receiptQuantity,
                                BigDecimal receiptCost,
                                BigDecimal issueQuantity,
                                BigDecimal issueCost,
                                BigDecimal closingQuantity,
                                BigDecimal closingCost) {
}
