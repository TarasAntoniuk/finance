package com.tarasantoniuk.finance.purchase.purchaseorder.exception;

/**
 * An invoice would receive more than an order line still expects (422).
 */
public class PurchaseOrderQuantityException extends RuntimeException {

    public PurchaseOrderQuantityException(String message) {
        super(message);
    }
}
