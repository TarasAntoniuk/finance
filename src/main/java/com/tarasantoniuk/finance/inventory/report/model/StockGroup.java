package com.tarasantoniuk.finance.inventory.report.model;

import com.tarasantoniuk.finance.inventory.report.dto.StockItem;
import com.tarasantoniuk.finance.inventory.report.dto.StockLot;
import com.tarasantoniuk.finance.inventory.report.dto.StockWarehouse;
import com.tarasantoniuk.finance.inventory.report.enums.StockDimension;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.Set;

/**
 * The key of a report line: the dimensions the report groups by, null for the others.
 */
public record StockGroup(StockWarehouse warehouse, StockItem item, StockLot lot) {

    public static final Comparator<StockGroup> ORDER = Comparator
            .comparing(StockGroup::warehouseCode, Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(StockGroup::itemCode, Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(StockGroup::lotReceivedAt, Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(StockGroup::lotId, Comparator.nullsFirst(Comparator.naturalOrder()));

    public static StockGroup of(StockLotRef ref, Set<StockDimension> dimensions) {
        return new StockGroup(
                dimensions.contains(StockDimension.WAREHOUSE) ? ref.warehouse() : null,
                dimensions.contains(StockDimension.ITEM) ? ref.item() : null,
                dimensions.contains(StockDimension.LOT) ? ref.lot() : null);
    }

    private String warehouseCode() {
        return warehouse != null ? warehouse.code() : null;
    }

    private String itemCode() {
        return item != null ? item.code() : null;
    }

    private LocalDateTime lotReceivedAt() {
        return lot != null ? lot.receivedAt() : null;
    }

    private Long lotId() {
        return lot != null ? lot.id() : null;
    }
}
