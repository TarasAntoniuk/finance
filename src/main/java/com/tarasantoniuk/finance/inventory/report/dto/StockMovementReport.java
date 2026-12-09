package com.tarasantoniuk.finance.inventory.report.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "Movements of a period, oldest first, with the costs of the filtered stock around them. Issued cost is positive")
public record StockMovementReport(Long organizationId,
                                  LocalDate from,
                                  LocalDate to,
                                  List<StockMovementLine> lines,
                                  BigDecimal openingCost,
                                  BigDecimal receiptCost,
                                  BigDecimal issueCost,
                                  BigDecimal closingCost) {
}
