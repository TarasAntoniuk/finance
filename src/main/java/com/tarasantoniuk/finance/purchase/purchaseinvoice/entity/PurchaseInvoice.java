package com.tarasantoniuk.finance.purchase.purchaseinvoice.entity;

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
 * Invoice received from a supplier for goods or services. Posting increases what the organization
 * owes the supplier in counterparty settlements.
 */
@Entity
@Table(
        name = "purchase_invoices",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_purchase_invoice_supplier_number",
                columnNames = {"organization_id", "supplier_id", "supplier_invoice_number"}),
        indexes = {
                @Index(name = "idx_purchase_invoice_org_date", columnList = "organization_id, transaction_date_time"),
                @Index(name = "idx_purchase_invoice_supplier", columnList = "supplier_id")
        }
)
public class PurchaseInvoice extends InvoiceDocument<PurchaseInvoiceLine> {

    public static final String DOCUMENT_TYPE = SettlementDocumentTypes.PURCHASE_INVOICE;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** BG-4 Seller */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supplier_id", nullable = false)
    private Counterparty supplier;

    /** BT-1 */
    @Column(name = "supplier_invoice_number", nullable = false, length = 50)
    private String supplierInvoiceNumber;

    /** Where the goods lines are received; required when the invoice has goods. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "warehouse_id")
    private Warehouse warehouse;

    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNumber ASC")
    private List<PurchaseInvoiceLine> lines = new ArrayList<>();

    @Override
    protected List<PurchaseInvoiceLine> lines() {
        return lines;
    }

    @Override
    protected void attach(PurchaseInvoiceLine line) {
        line.setInvoice(this);
    }

    public Long getId() {
        return id;
    }

    public Counterparty getSupplier() {
        return supplier;
    }

    public void setSupplier(Counterparty supplier) {
        this.supplier = supplier;
    }

    public String getSupplierInvoiceNumber() {
        return supplierInvoiceNumber;
    }

    public void setSupplierInvoiceNumber(String supplierInvoiceNumber) {
        this.supplierInvoiceNumber = supplierInvoiceNumber;
    }

    public Warehouse getWarehouse() {
        return warehouse;
    }

    public void setWarehouse(Warehouse warehouse) {
        this.warehouse = warehouse;
    }
}
