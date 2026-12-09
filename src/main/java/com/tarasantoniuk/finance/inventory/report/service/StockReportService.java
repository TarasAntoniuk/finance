package com.tarasantoniuk.finance.inventory.report.service;

import com.tarasantoniuk.finance.inventory.report.dto.StockBalanceLine;
import com.tarasantoniuk.finance.inventory.report.dto.StockBalanceReport;
import com.tarasantoniuk.finance.inventory.report.dto.StockFilter;
import com.tarasantoniuk.finance.inventory.report.dto.StockTurnoverLine;
import com.tarasantoniuk.finance.inventory.report.dto.StockTurnoverReport;
import com.tarasantoniuk.finance.inventory.report.dto.StockUnitBalance;
import com.tarasantoniuk.finance.inventory.report.dto.StockUnitTurnover;
import com.tarasantoniuk.finance.inventory.report.enums.StockDimension;
import com.tarasantoniuk.finance.inventory.report.model.StockAmounts;
import com.tarasantoniuk.finance.inventory.report.model.StockGroup;
import com.tarasantoniuk.finance.inventory.report.model.StockPeriod;
import com.tarasantoniuk.finance.inventory.report.model.StockTotalsRow;
import com.tarasantoniuk.finance.inventory.report.model.UnitCost;
import com.tarasantoniuk.finance.inventory.report.repository.StockReportRepository;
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
import java.util.TreeMap;
import java.util.function.Function;

/**
 * Stock balances and turnovers of one organization, summed from movements and grouped by any of
 * warehouse, item and lot. Dates are whole days: a balance "at" a date includes that day. Quantities
 * are totalled per unit, because quantities in different units do not add up.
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

    public StockBalanceReport balances(LocalDate date, StockFilter filter, Collection<StockDimension> groupBy) {
        Long organizationId = orgContext.resolveOrganizationId(filter.organizationId());
        Set<StockDimension> dimensions = normalize(groupBy);
        LocalDateTime endOfDay = StockPeriod.endOf(date);
        List<StockTotalsRow> rows = reportRepository.findTotals(organizationId, endOfDay, endOfDay, filter);

        List<StockBalanceLine> lines = group(rows, dimensions).entrySet().stream()
                .filter(entry -> entry.getValue().hasOpeningOrClosing())
                .sorted(Map.Entry.comparingByKey(StockGroup.ORDER))
                .map(entry -> toBalanceLine(entry.getKey(), entry.getValue()))
                .toList();
        List<StockUnitBalance> quantityByUnit = byUnit(rows).entrySet().stream()
                .filter(entry -> entry.getValue().closingQuantity().signum() != 0)
                .map(entry -> new StockUnitBalance(entry.getKey(), entry.getValue().closingQuantity()))
                .toList();

        return new StockBalanceReport(organizationId, date, List.copyOf(dimensions), lines, quantityByUnit,
                sum(lines, StockBalanceLine::cost));
    }

    public StockTurnoverReport turnovers(StockPeriod period, StockFilter filter, Collection<StockDimension> groupBy) {
        Long organizationId = orgContext.resolveOrganizationId(filter.organizationId());
        Set<StockDimension> dimensions = normalize(groupBy);
        List<StockTotalsRow> rows = reportRepository.findTotals(organizationId, period.start(), period.end(), filter);

        List<StockTurnoverLine> lines = group(rows, dimensions).entrySet().stream()
                .filter(entry -> !entry.getValue().isEmpty())
                .sorted(Map.Entry.comparingByKey(StockGroup.ORDER))
                .map(entry -> toTurnoverLine(entry.getKey(), entry.getValue()))
                .toList();
        List<StockUnitTurnover> quantityByUnit = byUnit(rows).entrySet().stream()
                .filter(entry -> !entry.getValue().isEmpty())
                .map(entry -> toUnitTurnover(entry.getKey(), entry.getValue()))
                .toList();

        return new StockTurnoverReport(organizationId, period.from(), period.to(), List.copyOf(dimensions), lines,
                quantityByUnit,
                sum(lines, StockTurnoverLine::openingCost),
                sum(lines, StockTurnoverLine::receiptCost),
                sum(lines, StockTurnoverLine::issueCost),
                sum(lines, StockTurnoverLine::closingCost));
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
            groups.merge(StockGroup.of(row.ref(), dimensions), row.amounts(), StockAmounts::add);
        }
        return groups;
    }

    private static Map<String, StockAmounts> byUnit(List<StockTotalsRow> rows) {
        Map<String, StockAmounts> units = new TreeMap<>();
        for (StockTotalsRow row : rows) {
            units.merge(row.ref().unitCode(), row.amounts(), StockAmounts::add);
        }
        return units;
    }

    private static StockBalanceLine toBalanceLine(StockGroup group, StockAmounts amounts) {
        return new StockBalanceLine(group.warehouse(), group.item(), group.lot(),
                amounts.closingQuantity(), amounts.closingCost(), closingUnitCost(group, amounts));
    }

    private static StockTurnoverLine toTurnoverLine(StockGroup group, StockAmounts amounts) {
        return new StockTurnoverLine(group.warehouse(), group.item(), group.lot(),
                amounts.openingQuantity(), amounts.openingCost(),
                amounts.receiptQuantity(), amounts.receiptCost(),
                amounts.issueQuantity(), amounts.issueCost(),
                amounts.closingQuantity(), amounts.closingCost(), closingUnitCost(group, amounts));
    }

    /**
     * Only a line of one item has a unit cost; a mix of items has neither one price nor one unit.
     */
    private static BigDecimal closingUnitCost(StockGroup group, StockAmounts amounts) {
        return group.item() != null ? UnitCost.of(amounts.closingCost(), amounts.closingQuantity()) : null;
    }

    private static StockUnitTurnover toUnitTurnover(String unitCode, StockAmounts amounts) {
        return new StockUnitTurnover(unitCode, amounts.openingQuantity(), amounts.receiptQuantity(),
                amounts.issueQuantity(), amounts.closingQuantity());
    }

    private static <T> BigDecimal sum(List<T> lines, Function<T, BigDecimal> amount) {
        return lines.stream().map(amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
