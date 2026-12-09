package com.tarasantoniuk.finance.inventory.stock.service;

import com.tarasantoniuk.finance.common.exception.ValidationException;
import com.tarasantoniuk.finance.core.counterparty.repository.CounterpartyRepository;
import com.tarasantoniuk.finance.core.item.entity.Item;
import com.tarasantoniuk.finance.core.item.repository.ItemRepository;
import com.tarasantoniuk.finance.core.organization.repository.OrganizationRepository;
import com.tarasantoniuk.finance.inventory.stock.entity.InventoryLot;
import com.tarasantoniuk.finance.inventory.stock.entity.InventoryLotBalance;
import com.tarasantoniuk.finance.inventory.stock.entity.InventoryMovement;
import com.tarasantoniuk.finance.inventory.stock.enums.MovementDirection;
import com.tarasantoniuk.finance.inventory.stock.exception.InsufficientStockException;
import com.tarasantoniuk.finance.inventory.stock.exception.StockConflictException;
import com.tarasantoniuk.finance.inventory.stock.model.StockDocumentRef;
import com.tarasantoniuk.finance.inventory.stock.model.StockIssue;
import com.tarasantoniuk.finance.inventory.stock.model.StockIssueLine;
import com.tarasantoniuk.finance.inventory.stock.model.StockMove;
import com.tarasantoniuk.finance.inventory.stock.model.StockMoveLine;
import com.tarasantoniuk.finance.inventory.stock.model.StockReceipt;
import com.tarasantoniuk.finance.inventory.stock.model.StockReceiptLine;
import com.tarasantoniuk.finance.inventory.stock.repository.InventoryLotBalanceRepository;
import com.tarasantoniuk.finance.inventory.stock.repository.InventoryLotRepository;
import com.tarasantoniuk.finance.inventory.stock.repository.InventoryMovementRepository;
import com.tarasantoniuk.finance.inventory.stock.repository.InventoryReservationRepository;
import com.tarasantoniuk.finance.inventory.warehouse.repository.WarehouseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Writes stock. Called by the services of documents that bring goods in, take them out or move them
 * between warehouses. Goods leave FIFO unless a transfer names the lot. Every write
 * locks the warehouse row first, so stock changes in one warehouse are serialised. Movements are
 * append-only; reversal writes storno rows. Lot balances are kept in step in the same transaction.
 */
@Service
@Transactional
public class StockService {

    private static final int COST_SCALE = 2;

    private final InventoryMovementRepository movementRepository;
    private final InventoryLotRepository lotRepository;
    private final InventoryLotBalanceRepository lotBalanceRepository;
    private final WarehouseRepository warehouseRepository;
    private final ItemRepository itemRepository;
    private final OrganizationRepository organizationRepository;
    private final InventoryValuationPolicy valuationPolicy;
    private final InventoryReservationRepository reservationRepository;
    private final CounterpartyRepository counterpartyRepository;

    public StockService(InventoryMovementRepository movementRepository,
                        InventoryLotRepository lotRepository,
                        InventoryLotBalanceRepository lotBalanceRepository,
                        WarehouseRepository warehouseRepository,
                        ItemRepository itemRepository,
                        OrganizationRepository organizationRepository,
                        InventoryValuationPolicy valuationPolicy,
                        InventoryReservationRepository reservationRepository,
                        CounterpartyRepository counterpartyRepository) {
        this.movementRepository = movementRepository;
        this.lotRepository = lotRepository;
        this.lotBalanceRepository = lotBalanceRepository;
        this.warehouseRepository = warehouseRepository;
        this.itemRepository = itemRepository;
        this.organizationRepository = organizationRepository;
        this.valuationPolicy = valuationPolicy;
        this.reservationRepository = reservationRepository;
        this.counterpartyRepository = counterpartyRepository;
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
        warehouseRepository.lockForStockWrite(receipt.warehouseId());

        for (StockReceiptLine line : mergeByItem(receipt.lines())) {
            InventoryLot lot = upsertLot(receipt, line.itemId());
            write(new MovementDraft(receipt.organizationId(), receipt.warehouseId(), lot,
                    receipt.dateTime(), MovementDirection.RECEIPT, line.quantity(), line.cost(),
                    receipt.document(), receipt.label(), null));
        }
    }

    /**
     * FIFO: each line takes lots of its item received on or before the issue date, oldest first. A partial
     * take costs its share of the lot; the last unit of a lot takes what is left of its cost, so rounding
     * never leaves cost behind. Goods other documents reserved cannot be taken; the document's own
     * reservations are used up and released.
     *
     * @return the cost of each line, in the order of the lines
     */
    public List<BigDecimal> issue(StockIssue issue) {
        if (issue.lines().isEmpty()) {
            throw new ValidationException("A stock issue needs at least one line");
        }
        valuationPolicy.requireFifo(issue.organizationId(), issue.dateTime().toLocalDate());
        warehouseRepository.lockForStockWrite(issue.warehouseId());

        List<BigDecimal> costs = new ArrayList<>(issue.lines().size());
        for (StockIssueLine line : issue.lines()) {
            requirePositive(line.quantity(), "Issued quantity");
            costs.add(issueOldestFirst(issue, line));
        }
        reservationRepository.deleteBySourceDocument(issue.document().type(), issue.document().id());
        return costs;
    }

    /**
     * Moves goods between two warehouses of the organization: each lot taken from the source arrives in the
     * target as the same lot, at the cost it carried. A line that names a lot takes from it; the others take
     * the oldest lots first. Lines with a lot go first, so FIFO lines cannot use up a lot a line asked for.
     * Goods reserved in the source cannot be moved.
     *
     * @return the cost moved by each line, in the order of the lines
     */
    public List<BigDecimal> transfer(StockMove move) {
        if (move.lines().isEmpty()) {
            throw new ValidationException("A stock transfer needs at least one line");
        }
        if (move.sourceWarehouseId().equals(move.targetWarehouseId())) {
            throw new ValidationException("A stock transfer needs two different warehouses");
        }
        move.lines().forEach(line -> requirePositive(line.quantity(), "Transferred quantity"));
        Stream.of(move.sourceWarehouseId(), move.targetWarehouseId())
                .sorted()
                .forEach(warehouseRepository::lockForStockWrite);
        ensureFreeToMove(move);

        BigDecimal[] costs = new BigDecimal[move.lines().size()];
        for (int index : linesWithLotFirst(move.lines())) {
            StockMoveLine line = move.lines().get(index);
            costs[index] = line.lotId() != null ? moveFromLot(move, line) : moveOldestFirst(move, line);
        }
        return Arrays.asList(costs);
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
                .forEach(warehouseRepository::lockForStockWrite);
        ensureLotsUnused(document);
        ensureReceivedGoodsStillThere(movements);

        Set<Long> alreadyReversed = movements.stream()
                .map(InventoryMovement::getStornoOfId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        movements.stream()
                .filter(movement -> movement.getStornoOfId() == null)
                .filter(movement -> !alreadyReversed.contains(movement.getId()))
                .forEach(this::writeStorno);
        ensureReservationsCovered(movements);
    }

    private BigDecimal issueOldestFirst(StockIssue issue, StockIssueLine line) {
        List<InventoryLotBalance> lots = lotBalanceRepository.findOldestFirst(issue.warehouseId(), line.itemId(),
                issue.dateTime());
        ensureAvailable(issue, line, lots);

        BigDecimal remaining = line.quantity();
        BigDecimal lineCost = BigDecimal.ZERO;
        for (InventoryLotBalance lot : lots) {
            if (remaining.signum() == 0) {
                break;
            }
            BigDecimal quantity = remaining.min(lot.getQuantity());
            BigDecimal cost = costOfTake(lot, quantity);
            write(new MovementDraft(issue.organizationId(), issue.warehouseId(), lot.getLot(), issue.dateTime(),
                    MovementDirection.ISSUE, quantity.negate(), cost.negate(), issue.document(), issue.label(),
                    null));
            remaining = remaining.subtract(quantity);
            lineCost = lineCost.add(cost);
        }
        return lineCost;
    }

    private static int[] linesWithLotFirst(List<StockMoveLine> lines) {
        return IntStream.range(0, lines.size())
                .boxed()
                .sorted(Comparator.comparing(index -> lines.get(index).lotId() == null))
                .mapToInt(Integer::intValue)
                .toArray();
    }

    private BigDecimal moveFromLot(StockMove move, StockMoveLine line) {
        InventoryLotBalance balance = lotBalanceRepository
                .findByWarehouseIdAndLotId(move.sourceWarehouseId(), line.lotId())
                .filter(found -> found.getItem().getId().equals(line.itemId()))
                .orElseThrow(() -> new InsufficientStockException("Item " + itemCode(line.itemId()) + ": lot #"
                        + line.lotId() + " has nothing of it in the source warehouse"));
        if (balance.getAvailableFrom().isAfter(move.dateTime())) {
            throw new InsufficientStockException("Lot \"" + balance.getLot().getLabel() + "\" arrived in the "
                    + "source warehouse on " + balance.getAvailableFrom() + ", after the transfer date "
                    + move.dateTime());
        }
        if (line.quantity().compareTo(balance.getQuantity()) > 0) {
            throw new InsufficientStockException("Lot \"" + balance.getLot().getLabel() + "\": "
                    + plain(line.quantity()) + " to transfer, but only " + plain(balance.getQuantity())
                    + " is left in the source warehouse");
        }
        return moveOut(move, balance, line.quantity());
    }

    private BigDecimal moveOldestFirst(StockMove move, StockMoveLine line) {
        List<InventoryLotBalance> lots = lotBalanceRepository.findOldestFirst(move.sourceWarehouseId(),
                line.itemId(), move.dateTime());
        BigDecimal available = lots.stream()
                .map(InventoryLotBalance::getQuantity)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (available.compareTo(line.quantity()) < 0) {
            throw new InsufficientStockException("Item " + itemCode(line.itemId()) + ": "
                    + plain(line.quantity()) + " to transfer, but only " + plain(available)
                    + " was in the source warehouse on " + move.dateTime() + " and is still left");
        }
        BigDecimal remaining = line.quantity();
        BigDecimal lineCost = BigDecimal.ZERO;
        for (InventoryLotBalance lot : lots) {
            if (remaining.signum() == 0) {
                break;
            }
            BigDecimal quantity = remaining.min(lot.getQuantity());
            lineCost = lineCost.add(moveOut(move, lot, quantity));
            remaining = remaining.subtract(quantity);
        }
        return lineCost;
    }

    private BigDecimal moveOut(StockMove move, InventoryLotBalance balance, BigDecimal quantity) {
        BigDecimal cost = costOfTake(balance, quantity);
        InventoryLot lot = balance.getLot();
        write(new MovementDraft(move.organizationId(), move.sourceWarehouseId(), lot, move.dateTime(),
                MovementDirection.ISSUE, quantity.negate(), cost.negate(), move.document(), move.label(), null));
        write(new MovementDraft(move.organizationId(), move.targetWarehouseId(), lot, move.dateTime(),
                MovementDirection.RECEIPT, quantity, cost, move.document(), move.label(), null));
        return cost;
    }

    /**
     * A transfer holds no reservations, so it may move only what nobody reserved in the source.
     */
    private void ensureFreeToMove(StockMove move) {
        Map<Long, BigDecimal> byItem = new LinkedHashMap<>();
        move.lines().forEach(line -> byItem.merge(line.itemId(), line.quantity(), BigDecimal::add));
        byItem.forEach((itemId, quantity) -> {
            BigDecimal onHand = lotBalanceRepository.sumOnHand(move.sourceWarehouseId(), itemId);
            BigDecimal reserved = reservationRepository.sumReserved(move.sourceWarehouseId(), itemId);
            BigDecimal free = onHand.subtract(reserved);
            if (quantity.compareTo(free) > 0) {
                throw new InsufficientStockException("Item " + itemCode(itemId) + ": " + plain(quantity)
                        + " to transfer, but only " + plain(free.max(BigDecimal.ZERO)) + " is free in the source "
                        + "warehouse; " + plain(reserved) + " is reserved by draft documents");
            }
        });
    }

    private static BigDecimal costOfTake(InventoryLotBalance lot, BigDecimal quantity) {
        if (quantity.compareTo(lot.getQuantity()) == 0) {
            return lot.getCost();
        }
        return lot.getCost().multiply(quantity).divide(lot.getQuantity(), COST_SCALE, RoundingMode.HALF_UP);
    }

    private void ensureAvailable(StockIssue issue, StockIssueLine line, List<InventoryLotBalance> lots) {
        BigDecimal available = lots.stream()
                .map(InventoryLotBalance::getQuantity)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (available.compareTo(line.quantity()) < 0) {
            throw new InsufficientStockException("Item " + itemCode(line.itemId()) + ": "
                    + plain(line.quantity()) + " to issue, but only "
                    + plain(available) + " received on or before "
                    + issue.dateTime() + " is left in the warehouse");
        }
        ensureNotReservedByOthers(issue, line);
    }

    private void ensureNotReservedByOthers(StockIssue issue, StockIssueLine line) {
        BigDecimal onHand = lotBalanceRepository.sumOnHand(issue.warehouseId(), line.itemId());
        BigDecimal reservedByOthers = reservationRepository.sumReservedByOthers(issue.warehouseId(), line.itemId(),
                issue.document().type(), issue.document().id());
        BigDecimal free = onHand.subtract(reservedByOthers);
        if (line.quantity().compareTo(free) > 0) {
            throw new InsufficientStockException("Item " + itemCode(line.itemId()) + ": "
                    + plain(line.quantity()) + " to issue, but only " + plain(free.max(BigDecimal.ZERO))
                    + " is free; " + plain(reservedByOthers) + " is reserved by other documents");
        }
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
        lot.setCounterparty(receipt.counterpartyId() != null
                ? counterpartyRepository.getReferenceById(receipt.counterpartyId())
                : null);
        return lotRepository.save(lot);
    }

    private void ensureLotsUnused(StockDocumentRef document) {
        BigDecimal movedByOthers = movementRepository.sumQuantityMovedByOtherDocuments(document.type(), document.id());
        if (movedByOthers.signum() != 0) {
            throw new StockConflictException(document.type() + " #" + document.id() + ": "
                    + plain(movedByOthers.abs())
                    + " of its goods were already taken by other documents; reverse those documents first");
        }
    }

    /**
     * Reversing takes back the goods the document brought into a warehouse, so they must still be there:
     * a transfer cannot be reversed once the target warehouse sold or moved them on.
     */
    private void ensureReceivedGoodsStillThere(List<InventoryMovement> movements) {
        Set<Long> reversed = movements.stream()
                .map(InventoryMovement::getStornoOfId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<WarehouseLot, BigDecimal> received = new LinkedHashMap<>();
        Map<WarehouseLot, InventoryMovement> examples = new LinkedHashMap<>();
        movements.stream()
                .filter(movement -> movement.getStornoOfId() == null && !reversed.contains(movement.getId()))
                .filter(movement -> movement.getQuantity().signum() > 0)
                .forEach(movement -> {
                    WarehouseLot key = new WarehouseLot(movement.getWarehouse().getId(), movement.getLot().getId());
                    received.merge(key, movement.getQuantity(), BigDecimal::add);
                    examples.putIfAbsent(key, movement);
                });
        received.forEach((key, quantity) -> {
            BigDecimal left = lotBalanceRepository.findByWarehouseIdAndLotId(key.warehouseId(), key.lotId())
                    .map(InventoryLotBalance::getQuantity)
                    .orElse(BigDecimal.ZERO);
            if (left.compareTo(quantity) < 0) {
                InventoryMovement example = examples.get(key);
                throw new StockConflictException("Lot \"" + example.getLot().getLabel() + "\" in warehouse "
                        + example.getWarehouse().getCode() + ": " + plain(quantity.subtract(left))
                        + " of the goods this document brought in were already taken by other documents; "
                        + "reverse those documents first");
            }
        });
    }

    /**
     * Reversing a receipt takes goods away; draft documents must still find what they reserved.
     */
    private void ensureReservationsCovered(List<InventoryMovement> movements) {
        movements.stream()
                .filter(movement -> movement.getStornoOfId() == null && movement.getQuantity().signum() > 0)
                .map(movement -> new WarehouseItem(movement.getWarehouse().getId(), movement.getItem().getId()))
                .distinct()
                .forEach(this::ensureReservationCovered);
    }

    private void ensureReservationCovered(WarehouseItem key) {
        BigDecimal onHand = lotBalanceRepository.sumOnHand(key.warehouseId(), key.itemId());
        BigDecimal reserved = reservationRepository.sumReserved(key.warehouseId(), key.itemId());
        if (reserved.compareTo(onHand) > 0) {
            throw new StockConflictException("Item " + itemCode(key.itemId()) + ": " + plain(reserved)
                    + " is reserved by draft documents but only " + plain(onHand)
                    + " would be left; release those reservations first");
        }
    }

    private String itemCode(Long itemId) {
        return itemRepository.findById(itemId).map(Item::getCode).orElse("#" + itemId);
    }

    private static String plain(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private void writeStorno(InventoryMovement original) {
        write(new MovementDraft(original.getOrganization().getId(), original.getWarehouse().getId(),
                original.getLot(), original.getMovementDateTime(), original.getDirection(),
                original.getQuantity().negate(), original.getCost().negate(),
                new StockDocumentRef(original.getSourceDocumentType(), original.getSourceDocumentId()),
                original.getDocumentLabel(), original.getId()));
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
        movement.setDocumentLabel(draft.documentLabel());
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
            lotBalanceRepository.delete(balance);
            return;
        }
        if (isArrival(draft) && draft.dateTime().isAfter(balance.getAvailableFrom())) {
            balance.setAvailableFrom(draft.dateTime());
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
        balance.setAvailableFrom(isArrival(draft)
                ? draft.dateTime()
                : movementRepository.findLastArrival(draft.warehouseId(), draft.lot().getId())
                        .orElse(draft.lot().getDocumentDateTime()));
        return balance;
    }

    /** Goods arriving, as opposed to a storno row giving issued goods back. */
    private static boolean isArrival(MovementDraft draft) {
        return draft.direction() == MovementDirection.RECEIPT && draft.stornoOfId() == null;
    }

    private static void requirePositive(BigDecimal value, String what) {
        if (value == null || value.signum() <= 0) {
            throw new ValidationException(what + " must be positive");
        }
    }

    private record WarehouseItem(Long warehouseId, Long itemId) {
    }

    private record WarehouseLot(Long warehouseId, Long lotId) {
    }

    private record MovementDraft(Long organizationId,
                                 Long warehouseId,
                                 InventoryLot lot,
                                 LocalDateTime dateTime,
                                 MovementDirection direction,
                                 BigDecimal quantity,
                                 BigDecimal cost,
                                 StockDocumentRef source,
                                 String documentLabel,
                                 Long stornoOfId) {
    }
}
