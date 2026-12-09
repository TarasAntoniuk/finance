package com.tarasantoniuk.finance.inventory.transfer.repository;

import com.tarasantoniuk.finance.common.document.enums.DocumentStatus;
import com.tarasantoniuk.finance.inventory.transfer.entity.StockTransfer;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface StockTransferRepository extends JpaRepository<StockTransfer, Long> {

    @Query("""
            SELECT DISTINCT t FROM StockTransfer t
            JOIN FETCH t.organization
            JOIN FETCH t.sourceWarehouse
            JOIN FETCH t.targetWarehouse
            LEFT JOIN FETCH t.lines l
            LEFT JOIN FETCH l.item
            LEFT JOIN FETCH l.lot
            WHERE t.id = :id
            """)
    Optional<StockTransfer> findByIdWithDetails(@Param("id") Long id);

    /**
     * Row lock held until the transaction ends; serialises edits and status changes of one transfer.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM StockTransfer t WHERE t.id = :id")
    Optional<StockTransfer> findByIdForUpdate(@Param("id") Long id);

    /**
     * Transfers touching the warehouse, as source or target.
     */
    @Query(value = """
            SELECT t FROM StockTransfer t
            JOIN FETCH t.organization
            JOIN FETCH t.sourceWarehouse
            JOIN FETCH t.targetWarehouse
            WHERE (:organizationId IS NULL OR t.organization.id = :organizationId)
              AND (:warehouseId IS NULL OR t.sourceWarehouse.id = :warehouseId OR t.targetWarehouse.id = :warehouseId)
              AND (:status IS NULL OR t.status = :status)
            """,
            countQuery = """
            SELECT COUNT(t) FROM StockTransfer t
            WHERE (:organizationId IS NULL OR t.organization.id = :organizationId)
              AND (:warehouseId IS NULL OR t.sourceWarehouse.id = :warehouseId OR t.targetWarehouse.id = :warehouseId)
              AND (:status IS NULL OR t.status = :status)
            """)
    Page<StockTransfer> search(@Param("organizationId") Long organizationId,
                               @Param("warehouseId") Long warehouseId,
                               @Param("status") DocumentStatus status,
                               Pageable pageable);
}
