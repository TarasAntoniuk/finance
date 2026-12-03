package com.tarasantoniuk.finance.inventory.report.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@Schema(description = "Current stock of an item in a warehouse. Free = on hand - reserved: what new documents can reserve or issue")
public record StockAvailabilityLine(StockWarehouse warehouse,
                                    StockItem item,
                                    BigDecimal onHand,
                                    BigDecimal reserved,
                                    BigDecimal free) {
}
