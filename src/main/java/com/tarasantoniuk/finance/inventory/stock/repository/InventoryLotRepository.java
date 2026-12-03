package com.tarasantoniuk.finance.inventory.stock.repository;

import com.tarasantoniuk.finance.inventory.stock.entity.InventoryLot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface InventoryLotRepository extends JpaRepository<InventoryLot, Long> {

    Optional<InventoryLot> findByDocumentTypeAndDocumentIdAndItemId(String documentType, Long documentId, Long itemId);
}
