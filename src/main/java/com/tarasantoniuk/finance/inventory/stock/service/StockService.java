package com.tarasantoniuk.finance.inventory.stock.service;

import com.tarasantoniuk.finance.common.exception.ValidationException;
import com.tarasantoniuk.finance.core.item.repository.ItemRepository;
import com.tarasantoniuk.finance.core.organization.repository.OrganizationRepository;
import com.tarasantoniuk.finance.inventory.stock.entity.InventoryLot;
import com.tarasantoniuk.finance.inventory.stock.entity.InventoryLotBalance;
import com.tarasantoniuk.finance.inventory.stock.entity.InventoryMovement;
import com.tarasantoniuk.finance.inventory.stock.enums.MovementDirection;
import com.tarasantoniuk.finance.inventory.stock.exception.StockConflictException;
import com.tarasantoniuk.finance.inventory.stock.model.StockDocumentRef;
import com.tarasantoniuk.finance.inventory.stock.model.StockReceipt;
import com.tarasantoniuk.finance.inventory.stock.model.StockReceiptLine;
import com.tarasantoniuk.finance.inventory.stock.repository.InventoryLotBalanceRepository;
import com.tarasantoniuk.finance.inventory.stock.repository.InventoryLotRepository;
import com.tarasantoniuk.finance.inventory.stock.repository.InventoryMovementRepository;
import com.tarasantoniuk.finance.inventory.warehouse.exception.WarehouseNotFoundException;
import com.tarasantoniuk.finance.inventory.warehouse.repository.WarehouseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Writes stock. Called by the services of documents that bring goods in or take them out. Every write
 * locks the warehouse row first, so stock changes in one warehouse are serialised. Movements are
 * append-only; reversal writes storno rows. Lot balances are kept in step in the same transaction.
 */
@Service
@Transactional
public class StockService {

    private final InventoryMovementRepository movementRepository;
    private final InventoryLotRepository lotRepository;
    private final InventoryLotBalanceRepository lotBalanceRepository;
    private final WarehouseRepository warehouseRepository;
    private final ItemRepository itemRepository;
    private final OrganizationRepository organizationRepository;
    private final InventoryValuationPolicy valuationPolicy;

    public StockService(InventoryMovementRepository movementRepository,
                        InventoryLotRepository lotRepository,
                        InventoryLotBalanceRepository lotBalanceRepository,
                        WarehouseRepository warehouseRepository,
                        ItemRepository itemRepository,
                        OrganizationRepository organizationRepository,
                        InventoryValuationPolicy valuationPolicy) {
        this.movementRepository = movementRepository;
        this.lotRepository = lotRepository;
        this.lotBalanceRepository = lotBalanceRepository;
        this.warehouseRepository = warehouseRepository;
        this.itemRepository = itemRepository;
        this.organizationRepository = organizationRepository;
        this.valuationPolicy = valuationPolicy;
    }

    /**
     * The receipt document becomes the lot of each item it brings in; several lines of one item make
     * one lot.
     */
    public void receive(StockReceipt receipt) {
        if (receipt.lines().isEmpty()) {
            throw new ValidationException("A stock receipt needs at least one line");
        }
        valuationPolicy.requireCostCurrency(receipt.organizationId(), receipt.dateTime().toLocalDate(),
                receipt.currencyId());
        lockWarehouse(receipt.warehouseId());

        for (StockReceiptLine line : mergeByItem(receipt.lines())) {
            InventoryLot lot = upsertLot(receipt, line.itemId());
            write(new MovementDraft(receipt.organizationId(), receipt.warehouseId(), lot,
                    receipt.dateTime(), MovementDirection.RECEIPT, line.quantity(), line.cost(),
                    receipt.document(), null));
        }
    }

    /**
     * Storno of everything the document wrote. Refused while other documents have taken goods from the
     * lots it brought in.
     */
    public void reverse(StockDocumentRef document) {
        List<InventoryMovement> movements = movementRepository.findBySourceDocument(document.type(), document.id());
        if (movements.isEmpty()) {
            return;
        }
        movements.stream()
                .map(movement -> movement.getWarehouse().getId())
                .distinct()
                .sorted()
                .forEach(this::lockWarehouse);
        ensureLotsUnused(document);

        Set<Long> alreadyReversed = movements.stream()
                .map(InventoryMovement::getStornoOfId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        movements.stream()
                .filter(movement -> movement.getStornoOfId() == null)
                .filter(movement -> !alreadyReversed.contains(movement.getId()))
                .forEach(this::writeStorno);
    }

    private static List<StockReceiptLine> mergeByItem(List<StockReceiptLine> lines) {
        Map<Long, StockReceiptLine> byItem = new LinkedHashMap<>();
        for (StockReceiptLine line : lines) {
            requirePositive(line.quantity(), "Received quantity");
            if (line.cost() == null || line.cost().signum() < 0) {
                throw new ValidationException("Received cost must not be negative");
            }
            byItem.merge(line.itemId(), line, (first, second) -> new StockReceiptLine(first.itemId(),
                    first.quantity().add(second.quantity()), first.cost().add(second.cost())));
        }
        return List.copyOf(byItem.values());
    }

    private InventoryLot upsertLot(StockReceipt receipt, Long itemId) {
        StockDocumentRef document = receipt.document();
        InventoryLot lot = lotRepository.findByDocumentTypeAndDocumentIdAndItemId(document.type(), document.id(), itemId)
                .orElseGet(InventoryLot::new);
        lot.setOrganization(organizationRepository.getReferenceById(receipt.organizationId()));
        lot.setItem(itemRepository.getReferenceById(itemId));
        lot.setDocumentType(document.type());
        lot.setDocumentId(document.id());
        lot.setDocumentDateTime(receipt.dateTime());
        lot.setLabel(receipt.label());
        return lotRepository.save(lot);
    }

    private void ensureLotsUnused(StockDocumentRef document) {
        BigDecimal movedByOthers = movementRepository.sumQuantityMovedByOtherDocuments(document.type(), document.id());
        if (movedByOthers.signum() != 0) {
            throw new StockConflictException(document.type() + " #" + document.id() + ": "
                    + movedByOthers.abs().stripTrailingZeros().toPlainString()
                    + " of its goods were already taken by other documents; reverse those documents first");
        }
    }

    private void writeStorno(InventoryMovement original) {
        write(new MovementDraft(original.getOrganization().getId(), original.getWarehouse().getId(),
                original.getLot(), original.getMovementDateTime(), original.getDirection(),
                original.getQuantity().negate(), original.getCost().negate(),
                new StockDocumentRef(original.getSourceDocumentType(), original.getSourceDocumentId()),
                original.getId()));
    }

    private void write(MovementDraft draft) {
        InventoryMovement movement = new InventoryMovement();
        movement.setOrganization(organizationRepository.getReferenceById(draft.organizationId()));
        movement.setWarehouse(warehouseRepository.getReferenceById(draft.warehouseId()));
        movement.setItem(draft.lot().getItem());
        movement.setLot(draft.lot());
        movement.setMovementDateTime(draft.dateTime());
        movement.setDirection(draft.direction());
        movement.setQuantity(draft.quantity());
        movement.setCost(draft.cost());
        movement.setSourceDocumentType(draft.source().type());
        movement.setSourceDocumentId(draft.source().id());
        movement.setStornoOfId(draft.stornoOfId());
        movementRepository.save(movement);

        applyToLotBalance(draft);
    }

    private void applyToLotBalance(MovementDraft draft) {
        InventoryLotBalance balance = lotBalanceRepository
                .findByWarehouseIdAndLotId(draft.warehouseId(), draft.lot().getId())
                .orElseGet(() -> newLotBalance(draft));
        BigDecimal quantity = balance.getQuantity().add(draft.quantity());
        BigDecimal cost = balance.getCost().add(draft.cost());
        if (quantity.signum() < 0 || cost.signum() < 0) {
            throw new StockConflictException("Lot \"" + draft.lot().getLabel() + "\" would go negative");
        }
        if (quantity.signum() == 0) {
            if (balance.getId() != null) {
                lotBalanceRepository.delete(balance);
            }
            return;
        }
        balance.setQuantity(quantity);
        balance.setCost(cost);
        lotBalanceRepository.save(balance);
    }

    private InventoryLotBalance newLotBalance(MovementDraft draft) {
        InventoryLotBalance balance = new InventoryLotBalance();
        balance.setOrganization(organizationRepository.getReferenceById(draft.organizationId()));
        balance.setWarehouse(warehouseRepository.getReferenceById(draft.warehouseId()));
        balance.setItem(draft.lot().getItem());
        balance.setLot(draft.lot());
        balance.setLotDateTime(draft.lot().getDocumentDateTime());
        return balance;
    }

    private void lockWarehouse(Long warehouseId) {
        warehouseRepository.findByIdForUpdate(warehouseId)
                .orElseThrow(() -> new WarehouseNotFoundException(warehouseId));
    }

    private static void requirePositive(BigDecimal value, String what) {
        if (value == null || value.signum() <= 0) {
            throw new ValidationException(what + " must be positive");
        }
    }

    private record MovementDraft(Long organizationId,
                                 Long warehouseId,
                                 InventoryLot lot,
                                 LocalDateTime dateTime,
                                 MovementDirection direction,
                                 BigDecimal quantity,
                                 BigDecimal cost,
                                 StockDocumentRef source,
                                 Long stornoOfId) {
    }
}
