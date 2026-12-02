package com.tarasantoniuk.finance.sales.salesinvoice.exception;

import com.tarasantoniuk.finance.common.exception.ResourceNotFoundException;

public class SalesInvoiceNotFoundException extends ResourceNotFoundException {

    public SalesInvoiceNotFoundException(Long id) {
        super("Sales invoice", "id", id);
    }
}
