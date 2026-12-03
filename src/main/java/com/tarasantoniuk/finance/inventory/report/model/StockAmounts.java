package com.tarasantoniuk.finance.inventory.report.model;

import java.math.BigDecimal;

/**
 * Opening, received and issued quantity and cost of a group; closing is derived.
 */
public record StockAmounts(BigDecimal openingQuantity,
                           BigDecimal openingCost,
                           BigDecimal receiptQuantity,
                           BigDecimal receiptCost,
                           BigDecimal issueQuantity,
                           BigDecimal issueCost) {

    public static final StockAmounts ZERO = new StockAmounts(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
            BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

    public static StockAmounts of(StockTotalsRow row) {
        return new StockAmounts(row.openingQuantity(), row.openingCost(), row.receiptQuantity(), row.receiptCost(),
                row.issueQuantity(), row.issueCost());
    }

    public StockAmounts add(StockAmounts other) {
        return new StockAmounts(
                openingQuantity.add(other.openingQuantity),
                openingCost.add(other.openingCost),
                receiptQuantity.add(other.receiptQuantity),
                receiptCost.add(other.receiptCost),
                issueQuantity.add(other.issueQuantity),
                issueCost.add(other.issueCost));
    }

    public BigDecimal closingQuantity() {
        return openingQuantity.add(receiptQuantity).subtract(issueQuantity);
    }

    public BigDecimal closingCost() {
        return openingCost.add(receiptCost).subtract(issueCost);
    }

    public boolean hasOpeningOrClosing() {
        return openingQuantity.signum() != 0 || openingCost.signum() != 0
                || closingQuantity().signum() != 0 || closingCost().signum() != 0;
    }

    public boolean isEmpty() {
        return !hasOpeningOrClosing()
                && receiptQuantity.signum() == 0 && receiptCost.signum() == 0
                && issueQuantity.signum() == 0 && issueCost.signum() == 0;
    }
}
