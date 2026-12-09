package com.tarasantoniuk.finance.purchase.purchaseorder.exception;

import com.tarasantoniuk.finance.common.exception.ResourceNotFoundException;

public class PurchaseOrderNotFoundException extends ResourceNotFoundException {

    public PurchaseOrderNotFoundException(Long id) {
        super("Purchase order", "id", id);
    }
}
