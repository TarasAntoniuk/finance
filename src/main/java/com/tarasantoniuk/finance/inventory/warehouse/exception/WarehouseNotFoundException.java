package com.tarasantoniuk.finance.inventory.warehouse.exception;

import com.tarasantoniuk.finance.common.exception.ResourceNotFoundException;

public class WarehouseNotFoundException extends ResourceNotFoundException {

    public WarehouseNotFoundException(Long id) {
        super("Warehouse", "id", id);
    }
}
