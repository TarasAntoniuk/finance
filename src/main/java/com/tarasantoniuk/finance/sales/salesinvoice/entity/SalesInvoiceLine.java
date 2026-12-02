package com.tarasantoniuk.finance.sales.salesinvoice.entity;

import com.tarasantoniuk.finance.core.invoice.entity.InvoiceLine;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "sales_invoice_lines")
public class SalesInvoiceLine extends InvoiceLine {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false)
    private SalesInvoice invoice;

    public SalesInvoice getInvoice() {
        return invoice;
    }

    void setInvoice(SalesInvoice invoice) {
        this.invoice = invoice;
    }
}
