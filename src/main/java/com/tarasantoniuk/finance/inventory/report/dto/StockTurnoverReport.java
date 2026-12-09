package com.tarasantoniuk.finance.inventory.report.dto;

import com.tarasantoniuk.finance.inventory.report.enums.StockDimension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record StockTurnoverReport(Long organizationId,
                                  LocalDate from,
                                  LocalDate to,
                                  List<StockDimension> groupBy,
                                  List<StockTurnoverLine> lines,
                                  List<StockUnitTurnover> quantityByUnit,
                                  BigDecimal openingCost,
                                  BigDecimal receiptCost,
                                  BigDecimal issueCost,
                                  BigDecimal closingCost) {
}
