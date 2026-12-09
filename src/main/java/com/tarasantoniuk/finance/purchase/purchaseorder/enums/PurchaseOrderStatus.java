package com.tarasantoniuk.finance.purchase.purchaseorder.enums;

/**
 * DRAFT → CONFIRMED → RECEIVED, or CLOSED by hand. Only confirmed orders are expected in warehouses.
 */
public enum PurchaseOrderStatus {
    /** Editable; nothing is expected yet. */
    DRAFT,
    /** Prices and delivery dates are fixed; the goods are expected until invoices receive them. */
    CONFIRMED,
    /** Posted purchase invoices received every line in full. */
    RECEIVED,
    /** Closed by hand: what was not received is no longer expected. */
    CLOSED
}
