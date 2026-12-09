package com.tarasantoniuk.finance.inventory.stock.repository;

import com.tarasantoniuk.finance.inventory.stock.entity.InventoryMovement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface InventoryMovementRepository extends JpaRepository<InventoryMovement, Long> {

    @Query("""
            SELECT m FROM InventoryMovement m
            JOIN FETCH m.organization JOIN FETCH m.warehouse JOIN FETCH m.item JOIN FETCH m.lot
            WHERE m.sourceDocumentType = :type AND m.sourceDocumentId = :id
            ORDER BY m.id
            """)
    List<InventoryMovement> findBySourceDocument(@Param("type") String type, @Param("id") Long id);

    /**
     * Net quantity other documents have taken from the lots this document brought in.
     */
    @Query("""
            SELECT COALESCE(SUM(m.quantity), 0) FROM InventoryMovement m
            WHERE m.lot.documentType = :type AND m.lot.documentId = :id
              AND NOT (m.sourceDocumentType = :type AND m.sourceDocumentId = :id)
            """)
    BigDecimal sumQuantityMovedByOtherDocuments(@Param("type") String type, @Param("id") Long id);

    /**
     * When goods of a lot last arrived in a warehouse, storno rows left out.
     */
    @Query("""
            SELECT MAX(m.movementDateTime) FROM InventoryMovement m
            WHERE m.warehouse.id = :warehouseId AND m.lot.id = :lotId
              AND m.direction = com.tarasantoniuk.finance.inventory.stock.enums.MovementDirection.RECEIPT
              AND m.stornoOfId IS NULL
            """)
    Optional<LocalDateTime> findLastArrival(@Param("warehouseId") Long warehouseId, @Param("lotId") Long lotId);
}
