package com.tarasantoniuk.finance.inventory.warehouse.repository;

import com.tarasantoniuk.finance.inventory.warehouse.entity.Warehouse;
import com.tarasantoniuk.finance.inventory.warehouse.exception.WarehouseNotFoundException;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface WarehouseRepository extends JpaRepository<Warehouse, Long> {

    @Query("SELECT w FROM Warehouse w JOIN FETCH w.organization WHERE w.id = :id")
    Optional<Warehouse> findByIdWithOrganization(@Param("id") Long id);

    /**
     * Row lock held until the transaction ends; serialises every stock write in the warehouse.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM Warehouse w WHERE w.id = :id")
    Optional<Warehouse> findByIdForUpdate(@Param("id") Long id);

    /**
     * Locks the warehouse for a stock or reservation write; all such writes in one warehouse are serialised.
     */
    default void lockForStockWrite(Long id) {
        findByIdForUpdate(id).orElseThrow(() -> new WarehouseNotFoundException(id));
    }

    @Query("""
            SELECT COUNT(w) > 0 FROM Warehouse w
            WHERE w.organization.id = :organizationId AND w.code = :code
              AND (:excludedId IS NULL OR w.id <> :excludedId)
            """)
    boolean existsCode(@Param("organizationId") Long organizationId,
                       @Param("code") String code,
                       @Param("excludedId") Long excludedId);

    @Query(value = """
            SELECT w FROM Warehouse w
            JOIN FETCH w.organization
            WHERE (:organizationId IS NULL OR w.organization.id = :organizationId)
              AND (:activeOnly = false OR w.isActive = true)
            """,
            countQuery = """
            SELECT COUNT(w) FROM Warehouse w
            WHERE (:organizationId IS NULL OR w.organization.id = :organizationId)
              AND (:activeOnly = false OR w.isActive = true)
            """)
    Page<Warehouse> search(@Param("organizationId") Long organizationId,
                           @Param("activeOnly") boolean activeOnly,
                           Pageable pageable);
}
