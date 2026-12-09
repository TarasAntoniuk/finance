package com.tarasantoniuk.finance.inventory.stock.repository;

import com.tarasantoniuk.finance.inventory.stock.entity.InventoryLotBalance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface InventoryLotBalanceRepository extends JpaRepository<InventoryLotBalance, Long> {

    Optional<InventoryLotBalance> findByWarehouseIdAndLotId(Long warehouseId, Long lotId);

    @Query("""
            SELECT COALESCE(SUM(b.quantity), 0) FROM InventoryLotBalance b
            WHERE b.warehouse.id = :warehouseId AND b.item.id = :itemId
            """)
    BigDecimal sumOnHand(@Param("warehouseId") Long warehouseId, @Param("itemId") Long itemId);

    /**
     * Lots of an item that were in a warehouse on or before a moment, oldest lot first: the FIFO order.
     */
    @Query("""
            SELECT b FROM InventoryLotBalance b
            JOIN FETCH b.lot
            WHERE b.warehouse.id = :warehouseId AND b.item.id = :itemId AND b.availableFrom <= :dateTime
            ORDER BY b.lotDateTime, b.lot.id
            """)
    List<InventoryLotBalance> findOldestFirst(@Param("warehouseId") Long warehouseId,
                                              @Param("itemId") Long itemId,
                                              @Param("dateTime") LocalDateTime dateTime);
}
