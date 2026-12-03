package com.tarasantoniuk.finance.inventory.warehouse.exception;

import com.tarasantoniuk.finance.common.exception.ResourceAlreadyExistsException;

public class DuplicateWarehouseException extends ResourceAlreadyExistsException {

    public DuplicateWarehouseException(String code) {
        super("Warehouse", "code", code);
    }
}
