package com.tarasantoniuk.finance.inventory.report.service;

import com.tarasantoniuk.finance.common.csv.CsvWriter;
import com.tarasantoniuk.finance.inventory.report.dto.StockBalanceLine;
import com.tarasantoniuk.finance.inventory.report.dto.StockBalanceReport;
import com.tarasantoniuk.finance.inventory.report.dto.StockItem;
import com.tarasantoniuk.finance.inventory.report.dto.StockLot;
import com.tarasantoniuk.finance.inventory.report.dto.StockMovementLine;
import com.tarasantoniuk.finance.inventory.report.dto.StockMovementReport;
import com.tarasantoniuk.finance.inventory.report.dto.StockTurnoverLine;
import com.tarasantoniuk.finance.inventory.report.dto.StockTurnoverReport;
import com.tarasantoniuk.finance.inventory.report.dto.StockWarehouse;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Stock reports as CSV: one row per report line, then a total row. Dimensions the report does not
 * group by are left blank.
 */
public final class StockReportCsv {

    private static final List<String> DIMENSION_HEADERS = List.of("Warehouse code", "Warehouse", "Item code",
            "Item", "Unit", "Lot", "Lot date", "Supplier");
    private static final String TOTAL = "Total";

    private StockReportCsv() {
    }

    public static byte[] balances(StockBalanceReport report) {
        CsvWriter csv = new CsvWriter().row(withDimensions("Quantity", "Unit cost", "Cost"));
        for (StockBalanceLine line : report.lines()) {
            csv.row(withDimensions(line.warehouse(), line.item(), line.lot(),
                    line.quantity(), line.unitCost(), line.cost()));
        }
        return csv.row(total(null, null, report.totalCost())).toBytes();
    }

    public static byte[] turnovers(StockTurnoverReport report) {
        CsvWriter csv = new CsvWriter().row(withDimensions("Opening quantity", "Opening cost",
                "Received quantity", "Received cost", "Issued quantity", "Issued cost",
                "Closing quantity", "Closing unit cost", "Closing cost"));
        for (StockTurnoverLine line : report.lines()) {
            csv.row(withDimensions(line.warehouse(), line.item(), line.lot(),
                    line.openingQuantity(), line.openingCost(), line.receiptQuantity(), line.receiptCost(),
                    line.issueQuantity(), line.issueCost(), line.closingQuantity(), line.closingUnitCost(),
                    line.closingCost()));
        }
        return csv.row(total(null, report.openingCost(), null, report.receiptCost(), null, report.issueCost(),
                null, null, report.closingCost())).toBytes();
    }

    public static byte[] movements(StockMovementReport report) {
        CsvWriter csv = new CsvWriter().row(prepend(List.of("Date", "Document", "Direction", "Storno"),
                withDimensions("Quantity", "Unit cost", "Cost", "Lot quantity after", "Lot cost after")));
        for (StockMovementLine line : report.lines()) {
            csv.row(prepend(List.of(line.dateTime(), line.documentLabel(), line.direction(), line.storno()),
                    withDimensions(line.warehouse(), line.item(), line.lot(), line.quantity(), line.unitCost(),
                            line.cost(), line.lotBalanceQuantity(), line.lotBalanceCost())));
        }
        return csv.row()
                .row("Opening cost", report.openingCost())
                .row("Received cost", report.receiptCost())
                .row("Issued cost", report.issueCost())
                .row("Closing cost", report.closingCost())
                .toBytes();
    }

    private static Object[] withDimensions(String... amountHeaders) {
        List<Object> cells = new ArrayList<>(DIMENSION_HEADERS);
        cells.addAll(Arrays.asList(amountHeaders));
        return cells.toArray();
    }

    private static Object[] withDimensions(StockWarehouse warehouse, StockItem item, StockLot lot,
                                           Object... amounts) {
        List<Object> cells = new ArrayList<>();
        cells.add(warehouse != null ? warehouse.code() : null);
        cells.add(warehouse != null ? warehouse.name() : null);
        cells.add(item != null ? item.code() : null);
        cells.add(item != null ? item.name() : null);
        cells.add(item != null ? item.unitCode() : null);
        cells.add(lot != null ? lot.label() : null);
        cells.add(lot != null ? lot.receivedAt() : null);
        cells.add(lot != null && lot.supplier() != null ? lot.supplier().name() : null);
        cells.addAll(Arrays.asList(amounts));
        return cells.toArray();
    }

    private static Object[] total(Object... amounts) {
        Object[] cells = withDimensions(null, null, null, amounts);
        cells[0] = TOTAL;
        return cells;
    }

    private static Object[] prepend(List<?> first, Object[] rest) {
        List<Object> cells = new ArrayList<>(first);
        cells.addAll(Arrays.asList(rest));
        return cells.toArray();
    }
}
