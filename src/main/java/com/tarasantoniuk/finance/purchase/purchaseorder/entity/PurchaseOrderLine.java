package com.tarasantoniuk.finance.purchase.purchaseorder.entity;

import com.tarasantoniuk.finance.core.invoice.entity.InvoiceLine;
import com.tarasantoniuk.finance.inventory.warehouse.entity.Warehouse;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDate;

/**
 * Ordered item at a fixed price. Delivery date and warehouse are null when the line takes the order's.
 */
@Entity
@Table(name = "purchase_order_lines")
public class PurchaseOrderLine extends InvoiceLine {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private PurchaseOrder order;

    @Column(name = "delivery_date")
    private LocalDate deliveryDate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "warehouse_id")
    private Warehouse warehouse;

    public LocalDate expectedOn() {
        return deliveryDate != null ? deliveryDate : order.getDeliveryDate();
    }

    public Warehouse expectedIn() {
        return warehouse != null ? warehouse : order.getWarehouse();
    }

    public PurchaseOrder getOrder() {
        return order;
    }

    void setOrder(PurchaseOrder order) {
        this.order = order;
    }

    public LocalDate getDeliveryDate() {
        return deliveryDate;
    }

    public void setDeliveryDate(LocalDate deliveryDate) {
        this.deliveryDate = deliveryDate;
    }

    public Warehouse getWarehouse() {
        return warehouse;
    }

    public void setWarehouse(Warehouse warehouse) {
        this.warehouse = warehouse;
    }
}
