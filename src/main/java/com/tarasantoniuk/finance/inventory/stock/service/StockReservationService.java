package com.tarasantoniuk.finance.inventory.stock.service;

import com.tarasantoniuk.finance.common.exception.ValidationException;
import com.tarasantoniuk.finance.core.item.entity.Item;
import com.tarasantoniuk.finance.core.item.repository.ItemRepository;
import com.tarasantoniuk.finance.core.organization.repository.OrganizationRepository;
import com.tarasantoniuk.finance.inventory.stock.entity.InventoryReservation;
import com.tarasantoniuk.finance.inventory.stock.exception.InsufficientStockException;
import com.tarasantoniuk.finance.inventory.stock.model.StockDocumentRef;
import com.tarasantoniuk.finance.inventory.stock.model.StockIssueLine;
import com.tarasantoniuk.finance.inventory.stock.model.StockReservation;
import com.tarasantoniuk.finance.inventory.stock.repository.InventoryLotBalanceRepository;
import com.tarasantoniuk.finance.inventory.stock.repository.InventoryReservationRepository;
import com.tarasantoniuk.finance.inventory.warehouse.repository.WarehouseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Reservations of draft documents: goods of an item in a warehouse held for the document, not tied to
 * a lot. Free stock = on hand − reserved; a document can reserve only free stock. Reserving again
 * replaces the document's reservations. Every write locks the warehouse row, like stock writes.
 */
@Service
@Transactional
public class StockReservationService {

    private final InventoryReservationRepository reservationRepository;
    private final InventoryLotBalanceRepository lotBalanceRepository;
    private final WarehouseRepository warehouseRepository;
    private final ItemRepository itemRepository;
    private final OrganizationRepository organizationRepository;

    public StockReservationService(InventoryReservationRepository reservationRepository,
                                   InventoryLotBalanceRepository lotBalanceRepository,
                                   WarehouseRepository warehouseRepository,
                                   ItemRepository itemRepository,
                                   OrganizationRepository organizationRepository) {
        this.reservationRepository = reservationRepository;
        this.lotBalanceRepository = lotBalanceRepository;
        this.warehouseRepository = warehouseRepository;
        this.itemRepository = itemRepository;
        this.organizationRepository = organizationRepository;
    }

    public void reserve(StockReservation reservation) {
        if (reservation.lines().isEmpty()) {
            throw new ValidationException("A reservation needs at least one goods line");
        }
        warehouseRepository.lockForStockWrite(reservation.warehouseId());
        release(reservation.document());

        for (Map.Entry<Long, BigDecimal> entry : quantitiesByItem(reservation).entrySet()) {
            ensureFree(reservation, entry.getKey(), entry.getValue());
            save(reservation, entry.getKey(), entry.getValue());
        }
    }

    public void release(StockDocumentRef document) {
        reservationRepository.deleteBySourceDocument(document.type(), document.id());
    }

    @Transactional(readOnly = true)
    public boolean isReserved(StockDocumentRef document) {
        return reservationRepository.existsBySourceDocumentTypeAndSourceDocumentId(document.type(), document.id());
    }

    /**
     * Which of the given documents of one type hold reservations, in one query for a whole page.
     */
    @Transactional(readOnly = true)
    public Set<Long> findReserved(String documentType, Collection<Long> documentIds) {
        if (documentIds.isEmpty()) {
            return Set.of();
        }
        return reservationRepository.findReservedDocumentIds(documentType, documentIds);
    }

    private static Map<Long, BigDecimal> quantitiesByItem(StockReservation reservation) {
        Map<Long, BigDecimal> quantities = new LinkedHashMap<>();
        for (StockIssueLine line : reservation.lines()) {
            if (line.quantity() == null || line.quantity().signum() <= 0) {
                throw new ValidationException("Reserved quantity must be positive");
            }
            quantities.merge(line.itemId(), line.quantity(), BigDecimal::add);
        }
        return quantities;
    }

    private void ensureFree(StockReservation reservation, Long itemId, BigDecimal quantity) {
        BigDecimal onHand = lotBalanceRepository.sumOnHand(reservation.warehouseId(), itemId);
        BigDecimal reservedByOthers = reservationRepository.sumReservedByOthers(reservation.warehouseId(), itemId,
                reservation.document().type(), reservation.document().id());
        BigDecimal free = onHand.subtract(reservedByOthers);
        if (quantity.compareTo(free) > 0) {
            String item = itemRepository.findById(itemId).map(Item::getCode).orElse("#" + itemId);
            throw new InsufficientStockException("Item " + item + ": " + plain(quantity) + " to reserve, but only "
                    + plain(free.max(BigDecimal.ZERO)) + " is free (" + plain(onHand) + " on hand, "
                    + plain(reservedByOthers) + " reserved by other documents)");
        }
    }

    private void save(StockReservation reservation, Long itemId, BigDecimal quantity) {
        InventoryReservation entity = new InventoryReservation();
        entity.setOrganization(organizationRepository.getReferenceById(reservation.organizationId()));
        entity.setWarehouse(warehouseRepository.getReferenceById(reservation.warehouseId()));
        entity.setItem(itemRepository.getReferenceById(itemId));
        entity.setQuantity(quantity);
        entity.setSourceDocumentType(reservation.document().type());
        entity.setSourceDocumentId(reservation.document().id());
        reservationRepository.save(entity);
    }

    private static String plain(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }
}
