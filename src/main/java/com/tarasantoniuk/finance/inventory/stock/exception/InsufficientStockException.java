package com.tarasantoniuk.finance.inventory.stock.exception;

/**
 * The warehouse does not hold enough of an item, received on or before the issue date, to issue it.
 */
public class InsufficientStockException extends RuntimeException {

    public InsufficientStockException(String message) {
        super(message);
    }
}
