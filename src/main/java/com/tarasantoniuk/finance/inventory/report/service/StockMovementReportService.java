package com.tarasantoniuk.finance.inventory.report.service;

import com.tarasantoniuk.finance.inventory.report.dto.StockFilter;
import com.tarasantoniuk.finance.inventory.report.dto.StockMovementLine;
import com.tarasantoniuk.finance.inventory.report.dto.StockMovementReport;
import com.tarasantoniuk.finance.inventory.report.model.StockLotRef;
import com.tarasantoniuk.finance.inventory.report.model.StockMovementRow;
import com.tarasantoniuk.finance.inventory.report.model.StockPeriod;
import com.tarasantoniuk.finance.inventory.report.model.StockTotalsRow;
import com.tarasantoniuk.finance.inventory.report.model.UnitCost;
import com.tarasantoniuk.finance.inventory.report.repository.StockReportRepository;
import com.tarasantoniuk.finance.inventory.stock.enums.MovementDirection;
import com.tarasantoniuk.finance.security.authorization.OrganizationSecurityContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The documents behind stock turnovers: every movement of a period, each with what is left of its lot in
 * its warehouse afterwards.
 */
@Service
@Transactional(readOnly = true)
public class StockMovementReportService {

    private final StockReportRepository reportRepository;
    private final OrganizationSecurityContext orgContext;

    public StockMovementReportService(StockReportRepository reportRepository,
                                      OrganizationSecurityContext orgContext) {
        this.reportRepository = reportRepository;
        this.orgContext = orgContext;
    }

    public StockMovementReport movements(StockPeriod period, StockFilter filter) {
        Long organizationId = orgContext.resolveOrganizationId(filter.organizationId());
        Map<LotInWarehouse, LotBalance> balances = openingBalances(organizationId, period, filter);
        BigDecimal openingCost = balances.values().stream().map(LotBalance::cost)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<StockMovementLine> lines = new ArrayList<>();
        for (StockMovementRow row : reportRepository.findMovements(organizationId, period.start(), period.end(),
                filter)) {
            LotBalance after = balances.merge(LotInWarehouse.of(row.ref()),
                    new LotBalance(row.quantity(), row.cost()), LotBalance::add);
            lines.add(toLine(row, after));
        }

        BigDecimal receiptCost = costOf(lines, MovementDirection.RECEIPT);
        BigDecimal issueCost = costOf(lines, MovementDirection.ISSUE).negate();
        return new StockMovementReport(organizationId, period.from(), period.to(), lines,
                openingCost, receiptCost, issueCost, openingCost.add(receiptCost).subtract(issueCost));
    }

    private Map<LotInWarehouse, LotBalance> openingBalances(Long organizationId, StockPeriod period,
                                                            StockFilter filter) {
        Map<LotInWarehouse, LotBalance> balances = new HashMap<>();
        for (StockTotalsRow row : reportRepository.findTotals(organizationId, period.start(), period.start(),
                filter)) {
            balances.put(LotInWarehouse.of(row.ref()),
                    new LotBalance(row.amounts().openingQuantity(), row.amounts().openingCost()));
        }
        return balances;
    }

    private static StockMovementLine toLine(StockMovementRow row, LotBalance after) {
        StockLotRef ref = row.ref();
        return new StockMovementLine(row.id(), row.dateTime(), ref.warehouse(), ref.item(), ref.lot(),
                row.direction(), row.documentType(), row.documentId(), row.documentLabel(),
                row.stornoOfId() != null, row.quantity(), row.cost(), UnitCost.of(row.cost(), row.quantity()),
                after.quantity(), after.cost());
    }

    private static BigDecimal costOf(List<StockMovementLine> lines, MovementDirection direction) {
        return lines.stream()
                .filter(line -> line.direction() == direction)
                .map(StockMovementLine::cost)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private record LotInWarehouse(Long warehouseId, Long lotId) {

        static LotInWarehouse of(StockLotRef ref) {
            return new LotInWarehouse(ref.warehouseId(), ref.lotId());
        }
    }

    private record LotBalance(BigDecimal quantity, BigDecimal cost) {

        LotBalance add(LotBalance other) {
            return new LotBalance(quantity.add(other.quantity), cost.add(other.cost));
        }
    }
}
