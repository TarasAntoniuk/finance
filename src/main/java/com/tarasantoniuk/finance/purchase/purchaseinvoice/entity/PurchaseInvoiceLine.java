package com.tarasantoniuk.finance.purchase.purchaseinvoice.entity;

import com.tarasantoniuk.finance.core.invoice.entity.InvoiceLine;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "purchase_invoice_lines")
public class PurchaseInvoiceLine extends InvoiceLine {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false)
    private PurchaseInvoice invoice;

    public PurchaseInvoice getInvoice() {
        return invoice;
    }

    void setInvoice(PurchaseInvoice invoice) {
        this.invoice = invoice;
    }
}
