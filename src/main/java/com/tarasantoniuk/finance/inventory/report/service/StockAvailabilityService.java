package com.tarasantoniuk.finance.inventory.report.service;

import com.tarasantoniuk.finance.inventory.report.dto.StockAvailabilityLine;
import com.tarasantoniuk.finance.inventory.report.dto.StockItem;
import com.tarasantoniuk.finance.inventory.report.dto.StockWarehouse;
import com.tarasantoniuk.finance.inventory.report.model.StockQuantityRow;
import com.tarasantoniuk.finance.inventory.report.repository.StockReportRepository;
import com.tarasantoniuk.finance.security.authorization.OrganizationSecurityContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Current on-hand, reserved and free stock per warehouse and item of one organization.
 */
@Service
@Transactional(readOnly = true)
public class StockAvailabilityService {

    private static final Comparator<StockAvailabilityLine> ORDER = Comparator
            .comparing((StockAvailabilityLine line) -> line.warehouse().code())
            .thenComparing(line -> line.item().code());

    private final StockReportRepository reportRepository;
    private final OrganizationSecurityContext orgContext;

    public StockAvailabilityService(StockReportRepository reportRepository, OrganizationSecurityContext orgContext) {
        this.reportRepository = reportRepository;
        this.orgContext = orgContext;
    }

    public List<StockAvailabilityLine> getAvailability(Long organizationId, Long warehouseId, Long itemId) {
        Long scopedOrganizationId = orgContext.resolveOrganizationId(organizationId);
        Map<Key, Quantities> byKey = new HashMap<>();
        for (StockQuantityRow row : reportRepository.findOnHand(scopedOrganizationId, warehouseId, itemId)) {
            byKey.merge(Key.of(row), new Quantities(row.quantity(), BigDecimal.ZERO), Quantities::add);
        }
        for (StockQuantityRow row : reportRepository.findReserved(scopedOrganizationId, warehouseId, itemId)) {
            byKey.merge(Key.of(row), new Quantities(BigDecimal.ZERO, row.quantity()), Quantities::add);
        }
        return byKey.entrySet().stream()
                .map(entry -> new StockAvailabilityLine(entry.getKey().warehouse(), entry.getKey().item(),
                        entry.getValue().onHand(), entry.getValue().reserved(),
                        entry.getValue().onHand().subtract(entry.getValue().reserved())))
                .sorted(ORDER)
                .toList();
    }

    private record Key(StockWarehouse warehouse, StockItem item) {

        static Key of(StockQuantityRow row) {
            return new Key(new StockWarehouse(row.warehouseId(), row.warehouseCode(), row.warehouseName()),
                    new StockItem(row.itemId(), row.itemCode(), row.itemName(), row.unitCode()));
        }
    }

    private record Quantities(BigDecimal onHand, BigDecimal reserved) {

        Quantities add(Quantities other) {
            return new Quantities(onHand.add(other.onHand), reserved.add(other.reserved));
        }
    }
}
