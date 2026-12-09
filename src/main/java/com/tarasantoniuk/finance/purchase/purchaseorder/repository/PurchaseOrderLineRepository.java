package com.tarasantoniuk.finance.purchase.purchaseorder.repository;

import com.tarasantoniuk.finance.purchase.purchaseorder.entity.PurchaseOrderLine;
import com.tarasantoniuk.finance.purchase.purchaseorder.enums.PurchaseOrderStatus;
import com.tarasantoniuk.finance.core.item.enums.ItemType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface PurchaseOrderLineRepository extends JpaRepository<PurchaseOrderLine, Long> {

    @Query("""
            SELECT l FROM PurchaseOrderLine l
            JOIN FETCH l.order o
            JOIN FETCH o.organization
            JOIN FETCH l.item
            WHERE l.id IN :ids
            """)
    List<PurchaseOrderLine> findAllWithOrder(@Param("ids") Collection<Long> ids);

    /**
     * Goods lines of orders in the given status; warehouse filtering is left to the caller, because a
     * line may take the order's warehouse.
     */
    @Query("""
            SELECT l FROM PurchaseOrderLine l
            JOIN FETCH l.order o
            JOIN FETCH o.supplier
            JOIN FETCH o.currency
            LEFT JOIN FETCH o.warehouse
            LEFT JOIN FETCH l.warehouse
            JOIN FETCH l.item i
            WHERE o.status = :status AND i.type = :goods
              AND (:organizationId IS NULL OR o.organization.id = :organizationId)
              AND (:itemId IS NULL OR i.id = :itemId)
            """)
    List<PurchaseOrderLine> findGoodsLines(@Param("status") PurchaseOrderStatus status,
                                           @Param("goods") ItemType goods,
                                           @Param("organizationId") Long organizationId,
                                           @Param("itemId") Long itemId);
}
