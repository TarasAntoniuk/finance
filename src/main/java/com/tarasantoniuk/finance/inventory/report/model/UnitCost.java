package com.tarasantoniuk.finance.inventory.report.model;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Cost of one unit, shown in reports; stock itself never stores it.
 */
public final class UnitCost {

    private static final int SCALE = 4;

    private UnitCost() {
    }

    /**
     * @return null when there is no quantity to divide by
     */
    public static BigDecimal of(BigDecimal cost, BigDecimal quantity) {
        if (quantity.signum() == 0) {
            return null;
        }
        return cost.divide(quantity, SCALE, RoundingMode.HALF_UP);
    }
}
