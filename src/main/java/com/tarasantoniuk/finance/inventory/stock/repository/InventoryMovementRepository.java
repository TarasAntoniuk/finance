package com.tarasantoniuk.finance.inventory.stock.repository;

import com.tarasantoniuk.finance.inventory.stock.entity.InventoryMovement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;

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
}
