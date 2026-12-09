package com.tarasantoniuk.finance.inventory.transfer.exception;

import com.tarasantoniuk.finance.common.exception.ResourceNotFoundException;

public class StockTransferNotFoundException extends ResourceNotFoundException {

    public StockTransferNotFoundException(Long id) {
        super("Stock transfer", "id", id);
    }
}
