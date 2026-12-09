package com.tarasantoniuk.finance.purchase.purchaseorder.model;

import java.math.BigDecimal;

/**
 * What posted purchase invoices received against one order line.
 */
public record ReceivedQuantity(Long orderLineId, BigDecimal quantity) {
}
