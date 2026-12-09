package com.tarasantoniuk.finance.inventory.report.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@Schema(description = "Quantities of all lines measured in one unit; quantities in different units are never added")
public record StockUnitTurnover(String unitCode,
                                BigDecimal openingQuantity,
                                BigDecimal receiptQuantity,
                                BigDecimal issueQuantity,
                                BigDecimal closingQuantity) {
}
