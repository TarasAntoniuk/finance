package com.tarasantoniuk.finance.inventory.report.service;

import com.tarasantoniuk.finance.inventory.report.enums.StockDimension;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StockReportServiceNormalizeTest {

    @Test
    void normalize_WithoutDimensions_ShouldUseAllOfThem() {
        assertThat(StockReportService.normalize(null)).containsExactlyInAnyOrder(StockDimension.values());
        assertThat(StockReportService.normalize(List.of())).containsExactlyInAnyOrder(StockDimension.values());
    }

    @Test
    void normalize_ByLot_ShouldKeepTheItem() {
        assertThat(StockReportService.normalize(List.of(StockDimension.LOT)))
                .containsExactlyInAnyOrder(StockDimension.ITEM, StockDimension.LOT);
    }
}
