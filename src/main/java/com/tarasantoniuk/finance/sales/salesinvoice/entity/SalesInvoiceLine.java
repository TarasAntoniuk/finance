package com.tarasantoniuk.finance.sales.salesinvoice.entity;

import com.tarasantoniuk.finance.core.invoice.entity.InvoiceLine;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "sales_invoice_lines")
public class SalesInvoiceLine extends InvoiceLine {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false)
    private SalesInvoice invoice;

    /** Cost of the goods the line took from stock, in the accounting currency; set while posted. */
    @Column(name = "cost_of_goods", precision = 19, scale = 2)
    private BigDecimal costOfGoods;

    public SalesInvoice getInvoice() {
        return invoice;
    }

    void setInvoice(SalesInvoice invoice) {
        this.invoice = invoice;
    }

    public BigDecimal getCostOfGoods() {
        return costOfGoods;
    }

    public void setCostOfGoods(BigDecimal costOfGoods) {
        this.costOfGoods = costOfGoods;
    }
}
