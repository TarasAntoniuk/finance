package com.tarasantoniuk.finance.inventory.report.dto;

import com.tarasantoniuk.finance.inventory.report.enums.StockDimension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record StockBalanceReport(Long organizationId,
                                 LocalDate date,
                                 List<StockDimension> groupBy,
                                 List<StockBalanceLine> lines,
                                 List<StockUnitBalance> quantityByUnit,
                                 BigDecimal totalCost) {
}
