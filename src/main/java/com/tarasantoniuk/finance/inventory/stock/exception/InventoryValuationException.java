package com.tarasantoniuk.finance.inventory.stock.exception;

/**
 * Goods cannot be valued under the organization's accounting policy: no policy for the year, a cost in
 * another currency, or a valuation method that is not implemented yet.
 */
public class InventoryValuationException extends RuntimeException {

    public InventoryValuationException(String message) {
        super(message);
    }
}
