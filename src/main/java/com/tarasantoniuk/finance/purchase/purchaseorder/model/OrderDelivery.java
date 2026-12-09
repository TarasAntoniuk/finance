package com.tarasantoniuk.finance.purchase.purchaseorder.model;

import java.math.BigDecimal;

/**
 * Quantity an invoice line delivers against an order line.
 */
public record OrderDelivery(Long orderLineId, BigDecimal quantity) {
}
