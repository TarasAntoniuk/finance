package com.tarasantoniuk.finance.banking.bankreceipt.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.math.BigDecimal;

/**
 * Part of a customer payment explicitly assigned to one sales invoice.
 */
@Embeddable
public class BankReceiptAllocation {

    @Column(name = "sales_invoice_id", nullable = false)
    private Long salesInvoiceId;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    protected BankReceiptAllocation() {
    }

    public BankReceiptAllocation(Long salesInvoiceId, BigDecimal amount) {
        this.salesInvoiceId = salesInvoiceId;
        this.amount = amount;
    }

    public Long getSalesInvoiceId() {
        return salesInvoiceId;
    }

    public BigDecimal getAmount() {
        return amount;
    }
}
