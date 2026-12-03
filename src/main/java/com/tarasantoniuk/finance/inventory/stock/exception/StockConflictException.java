package com.tarasantoniuk.finance.inventory.stock.exception;

/**
 * A document cannot be reversed while other documents have used its stock, e.g. a receipt whose lot
 * was already issued. Those documents must be reversed first.
 */
public class StockConflictException extends RuntimeException {

    public StockConflictException(String message) {
        super(message);
    }
}
