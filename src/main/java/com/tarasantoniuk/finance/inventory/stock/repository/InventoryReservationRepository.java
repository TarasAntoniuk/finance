package com.tarasantoniuk.finance.inventory.stock.repository;

import com.tarasantoniuk.finance.inventory.stock.entity.InventoryReservation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Set;

public interface InventoryReservationRepository extends JpaRepository<InventoryReservation, Long> {

    boolean existsBySourceDocumentTypeAndSourceDocumentId(String type, Long id);

    @Query("""
            SELECT DISTINCT r.sourceDocumentId FROM InventoryReservation r
            WHERE r.sourceDocumentType = :type AND r.sourceDocumentId IN :ids
            """)
    Set<Long> findReservedDocumentIds(@Param("type") String type, @Param("ids") Collection<Long> ids);

    @Modifying(flushAutomatically = true, clearAutomatically = false)
    @Query("DELETE FROM InventoryReservation r WHERE r.sourceDocumentType = :type AND r.sourceDocumentId = :id")
    int deleteBySourceDocument(@Param("type") String type, @Param("id") Long id);

    /**
     * Quantity of an item in a warehouse reserved by documents other than the given one.
     */
    @Query("""
            SELECT COALESCE(SUM(r.quantity), 0) FROM InventoryReservation r
            WHERE r.warehouse.id = :warehouseId AND r.item.id = :itemId
              AND NOT (r.sourceDocumentType = :type AND r.sourceDocumentId = :id)
            """)
    BigDecimal sumReservedByOthers(@Param("warehouseId") Long warehouseId,
                                   @Param("itemId") Long itemId,
                                   @Param("type") String type,
                                   @Param("id") Long id);

    @Query("""
            SELECT COALESCE(SUM(r.quantity), 0) FROM InventoryReservation r
            WHERE r.warehouse.id = :warehouseId AND r.item.id = :itemId
            """)
    BigDecimal sumReserved(@Param("warehouseId") Long warehouseId, @Param("itemId") Long itemId);
}
