package com.tarasantoniuk.finance.inventory.report.service;

import com.tarasantoniuk.finance.common.exception.ValidationException;
import com.tarasantoniuk.finance.inventory.report.dto.StockBalanceLine;
import com.tarasantoniuk.finance.inventory.report.dto.StockBalanceReport;
import com.tarasantoniuk.finance.inventory.report.dto.StockTurnoverLine;
import com.tarasantoniuk.finance.inventory.report.dto.StockTurnoverReport;
import com.tarasantoniuk.finance.inventory.report.enums.StockDimension;
import com.tarasantoniuk.finance.inventory.report.model.StockAmounts;
import com.tarasantoniuk.finance.inventory.report.model.StockGroup;
import com.tarasantoniuk.finance.inventory.report.model.StockTotalsRow;
import com.tarasantoniuk.finance.inventory.report.repository.StockReportRepository;
import com.tarasantoniuk.finance.inventory.stock.enums.MovementDirection;
import com.tarasantoniuk.finance.security.authorization.OrganizationSecurityContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Stock balances and turnovers of one organization, summed from movements and grouped by any of
 * warehouse, item and lot. Dates are whole days: a balance "at" a date includes that day.
 */
@Service
@Transactional(readOnly = true)
public class StockReportService {

    private final StockReportRepository reportRepository;
    private final OrganizationSecurityContext orgContext;

    public StockReportService(StockReportRepository reportRepository, OrganizationSecurityContext orgContext) {
        this.reportRepository = reportRepository;
        this.orgContext = orgContext;
    }

    public StockBalanceReport balances(Long organizationId, LocalDate date, Long warehouseId, Long itemId,
                                       Collection<StockDimension> groupBy) {
        Long scopedOrganizationId = orgContext.resolveOrganizationId(organizationId);
        Set<StockDimension> dimensions = normalize(groupBy);
        LocalDateTime endOfDay = date.plusDays(1).atStartOfDay();

        List<StockBalanceLine> lines = group(findTotals(scopedOrganizationId, endOfDay, endOfDay, warehouseId, itemId),
                dimensions).entrySet().stream()
                .filter(entry -> entry.getValue().hasOpeningOrClosing())
                .sorted(Map.Entry.comparingByKey(StockGroup.ORDER))
                .map(entry -> toBalanceLine(entry.getKey(), entry.getValue()))
                .toList();

        return new StockBalanceReport(scopedOrganizationId, date, List.copyOf(dimensions), lines,
                sum(lines, StockBalanceLine::cost));
    }

    public StockTurnoverReport turnovers(Long organizationId, LocalDate from, LocalDate to, Long warehouseId,
                                         Long itemId, Collection<StockDimension> groupBy) {
        if (from.isAfter(to)) {
            throw new ValidationException("Period start " + from + " is after its end " + to);
        }
        Long scopedOrganizationId = orgContext.resolveOrganizationId(organizationId);
        Set<StockDimension> dimensions = normalize(groupBy);

        List<StockTurnoverLine> lines = group(findTotals(scopedOrganizationId, from.atStartOfDay(),
                to.plusDays(1).atStartOfDay(), warehouseId, itemId), dimensions).entrySet().stream()
                .filter(entry -> !entry.getValue().isEmpty())
                .sorted(Map.Entry.comparingByKey(StockGroup.ORDER))
                .map(entry -> toTurnoverLine(entry.getKey(), entry.getValue()))
                .toList();

        return new StockTurnoverReport(scopedOrganizationId, from, to, List.copyOf(dimensions), lines,
                sum(lines, StockTurnoverLine::openingCost),
                sum(lines, StockTurnoverLine::receiptCost),
                sum(lines, StockTurnoverLine::issueCost),
                sum(lines, StockTurnoverLine::closingCost));
    }

    private List<StockTotalsRow> findTotals(Long organizationId, LocalDateTime periodStart, LocalDateTime periodEnd,
                                            Long warehouseId, Long itemId) {
        return reportRepository.findTotals(organizationId, periodStart, periodEnd, warehouseId, itemId,
                MovementDirection.RECEIPT, MovementDirection.ISSUE);
    }

    /**
     * No dimensions means all of them; a lot belongs to one item, so grouping by lot keeps the item.
     */
    static Set<StockDimension> normalize(Collection<StockDimension> groupBy) {
        if (groupBy == null || groupBy.isEmpty()) {
            return EnumSet.allOf(StockDimension.class);
        }
        Set<StockDimension> dimensions = EnumSet.copyOf(groupBy);
        if (dimensions.contains(StockDimension.LOT)) {
            dimensions.add(StockDimension.ITEM);
        }
        return dimensions;
    }

    private static Map<StockGroup, StockAmounts> group(List<StockTotalsRow> rows, Set<StockDimension> dimensions) {
        Map<StockGroup, StockAmounts> groups = new HashMap<>();
        for (StockTotalsRow row : rows) {
            groups.merge(StockGroup.of(row, dimensions), StockAmounts.of(row), StockAmounts::add);
        }
        return groups;
    }

    private static StockBalanceLine toBalanceLine(StockGroup group, StockAmounts amounts) {
        return new StockBalanceLine(group.warehouse(), group.item(), group.lot(),
                amounts.closingQuantity(), amounts.closingCost());
    }

    private static StockTurnoverLine toTurnoverLine(StockGroup group, StockAmounts amounts) {
        return new StockTurnoverLine(group.warehouse(), group.item(), group.lot(),
                amounts.openingQuantity(), amounts.openingCost(),
                amounts.receiptQuantity(), amounts.receiptCost(),
                amounts.issueQuantity(), amounts.issueCost(),
                amounts.closingQuantity(), amounts.closingCost());
    }

    private static <T> BigDecimal sum(List<T> lines, Function<T, BigDecimal> amount) {
        return lines.stream().map(amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
