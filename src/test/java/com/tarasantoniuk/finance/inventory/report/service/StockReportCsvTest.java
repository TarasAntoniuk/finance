package com.tarasantoniuk.finance.inventory.report.service;

import com.tarasantoniuk.finance.inventory.report.dto.StockBalanceLine;
import com.tarasantoniuk.finance.inventory.report.dto.StockBalanceReport;
import com.tarasantoniuk.finance.inventory.report.dto.StockItem;
import com.tarasantoniuk.finance.inventory.report.dto.StockLot;
import com.tarasantoniuk.finance.inventory.report.dto.StockWarehouse;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StockReportCsvTest {

    @Test
    void balances_OfALotWithoutSupplier_ShouldLeaveTheSupplierBlank() {
        StockLot lot = new StockLot(1L, "Opening balance", LocalDateTime.of(2026, 5, 4, 10, 0),
                "OpeningBalance", 7L, null);
        StockBalanceLine line = new StockBalanceLine(new StockWarehouse(2L, "MAIN", "Main"),
                new StockItem(3L, "LAPTOP", "Laptop", "C62"), lot,
                new BigDecimal("2"), new BigDecimal("2000.00"), new BigDecimal("1000.0000"));
        StockBalanceReport report = new StockBalanceReport(1L, LocalDate.of(2026, 5, 31), List.of(),
                List.of(line), List.of(), new BigDecimal("2000.00"));

        String csv = new String(StockReportCsv.balances(report), StandardCharsets.UTF_8);

        assertThat(csv).contains("MAIN,Main,LAPTOP,Laptop,C62,Opening balance,2026-05-04T10:00,,2,1000.0000,2000.00\r\n");
    }
}
