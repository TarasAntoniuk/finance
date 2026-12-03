package com.tarasantoniuk.finance.inventory.stock.repository;

import com.tarasantoniuk.finance.inventory.stock.entity.InventoryLotBalance;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface InventoryLotBalanceRepository extends JpaRepository<InventoryLotBalance, Long> {

    Optional<InventoryLotBalance> findByWarehouseIdAndLotId(Long warehouseId, Long lotId);
}
