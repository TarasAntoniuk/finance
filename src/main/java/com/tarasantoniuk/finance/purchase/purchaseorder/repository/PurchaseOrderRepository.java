package com.tarasantoniuk.finance.purchase.purchaseorder.repository;

import com.tarasantoniuk.finance.purchase.purchaseorder.entity.PurchaseOrder;
import com.tarasantoniuk.finance.purchase.purchaseorder.enums.PurchaseOrderStatus;
import com.tarasantoniuk.finance.purchase.purchaseorder.model.ReceivedQuantity;
import com.tarasantoniuk.finance.common.document.enums.DocumentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, Long> {

    @Query("""
            SELECT DISTINCT o FROM PurchaseOrder o
            JOIN FETCH o.organization
            JOIN FETCH o.supplier
            JOIN FETCH o.contract
            JOIN FETCH o.currency
            LEFT JOIN FETCH o.warehouse
            LEFT JOIN FETCH o.lines l
            LEFT JOIN FETCH l.item
            LEFT JOIN FETCH l.warehouse
            WHERE o.id = :id
            """)
    Optional<PurchaseOrder> findByIdWithDetails(@Param("id") Long id);

    /**
     * Row lock held until the transaction ends; serialises edits, status changes and receipts of one order.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM PurchaseOrder o WHERE o.id = :id")
    Optional<PurchaseOrder> findByIdForUpdate(@Param("id") Long id);

    @Query(value = """
            SELECT o FROM PurchaseOrder o
            JOIN FETCH o.organization
            JOIN FETCH o.supplier
            JOIN FETCH o.contract
            JOIN FETCH o.currency
            LEFT JOIN FETCH o.warehouse
            WHERE (:organizationId IS NULL OR o.organization.id = :organizationId)
              AND (:supplierId IS NULL OR o.supplier.id = :supplierId)
              AND (:status IS NULL OR o.status = :status)
            """,
            countQuery = """
            SELECT COUNT(o) FROM PurchaseOrder o
            WHERE (:organizationId IS NULL OR o.organization.id = :organizationId)
              AND (:supplierId IS NULL OR o.supplier.id = :supplierId)
              AND (:status IS NULL OR o.status = :status)
            """)
    Page<PurchaseOrder> search(@Param("organizationId") Long organizationId,
                               @Param("supplierId") Long supplierId,
                               @Param("status") PurchaseOrderStatus status,
                               Pageable pageable);

    @Query("""
            SELECT new com.tarasantoniuk.finance.purchase.purchaseorder.model.ReceivedQuantity(l.purchaseOrderLine.id, SUM(l.quantity))
            FROM PurchaseInvoiceLine l
            WHERE l.purchaseOrderLine.order.id IN :orderIds AND l.invoice.status = :posted
            GROUP BY l.purchaseOrderLine.id
            """)
    List<ReceivedQuantity> findReceived(@Param("orderIds") Collection<Long> orderIds,
                                        @Param("posted") DocumentStatus posted);

    @Query("SELECT COUNT(l) > 0 FROM PurchaseInvoiceLine l WHERE l.purchaseOrderLine.order.id = :orderId")
    boolean isReferencedByInvoices(@Param("orderId") Long orderId);
}
