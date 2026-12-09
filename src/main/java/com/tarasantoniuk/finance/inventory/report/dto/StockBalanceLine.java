package com.tarasantoniuk.finance.inventory.report.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@Schema(description = "Stock of one group; warehouse, item or lot is null when the report does not group by it")
public record StockBalanceLine(StockWarehouse warehouse,
                               StockItem item,
                               StockLot lot,
                               BigDecimal quantity,
                               BigDecimal cost,
                               @Schema(description = "Cost / quantity, 4 decimals; null when nothing is left or the report does not group by item")
                               BigDecimal unitCost) {
}
