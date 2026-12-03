package com.tarasantoniuk.finance.sales.salesinvoice.entity;

import com.tarasantoniuk.finance.core.counterparty.entity.Counterparty;
import com.tarasantoniuk.finance.core.invoice.entity.InvoiceDocument;
import com.tarasantoniuk.finance.inventory.warehouse.entity.Warehouse;
import com.tarasantoniuk.finance.settlement.model.SettlementDocumentTypes;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.util.ArrayList;
import java.util.List;

/**
 * Invoice the organization issues to a customer for goods or services provided. The number is assigned
 * on the first posting and kept after unposting. Posting increases what the customer owes in
 * counterparty settlements.
 */
@Entity
@Table(
        name = "sales_invoices",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_sales_invoice_org_number",
                columnNames = {"organization_id", "number"}),
        indexes = {
                @Index(name = "idx_sales_invoice_org_date", columnList = "organization_id, transaction_date_time"),
                @Index(name = "idx_sales_invoice_customer", columnList = "customer_id")
        }
)
public class SalesInvoice extends InvoiceDocument<SalesInvoiceLine> {

    public static final String DOCUMENT_TYPE = SettlementDocumentTypes.SALES_INVOICE;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** BG-7 Buyer */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Counterparty customer;

    /** Where the goods lines are issued from; required when the invoice has goods. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "warehouse_id")
    private Warehouse warehouse;

    /** BT-1; empty until the first posting */
    @Column(length = 20)
    private String number;

    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNumber ASC")
    private List<SalesInvoiceLine> lines = new ArrayList<>();

    @Override
    protected List<SalesInvoiceLine> lines() {
        return lines;
    }

    @Override
    protected void attach(SalesInvoiceLine line) {
        line.setInvoice(this);
    }

    public boolean hasNumber() {
        return number != null;
    }

    public Long getId() {
        return id;
    }

    public Counterparty getCustomer() {
        return customer;
    }

    public void setCustomer(Counterparty customer) {
        this.customer = customer;
    }

    public String getNumber() {
        return number;
    }

    public void setNumber(String number) {
        this.number = number;
    }

    public Warehouse getWarehouse() {
        return warehouse;
    }

    public void setWarehouse(Warehouse warehouse) {
        this.warehouse = warehouse;
    }
}
