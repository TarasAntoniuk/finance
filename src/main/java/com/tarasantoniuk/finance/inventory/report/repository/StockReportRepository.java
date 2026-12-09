package com.tarasantoniuk.finance.inventory.report.repository;

import com.tarasantoniuk.finance.inventory.report.dto.StockFilter;
import com.tarasantoniuk.finance.inventory.report.model.StockMovementRow;
import com.tarasantoniuk.finance.inventory.report.model.StockQuantityRow;
import com.tarasantoniuk.finance.inventory.report.model.StockTotalsRow;
import com.tarasantoniuk.finance.inventory.stock.entity.InventoryMovement;
import com.tarasantoniuk.finance.inventory.stock.enums.MovementDirection;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface StockReportRepository extends Repository<InventoryMovement, Long> {

    String LOT_COLUMNS = """
            w.id, w.code, w.name, i.id, i.code, i.name, i.unitCode,
            l.id, l.label, l.documentDateTime, l.documentType, l.documentId, s.id, s.name
            """;

    String MOVEMENTS_OF_FILTER = """
            FROM InventoryMovement m
            JOIN m.warehouse w
            JOIN m.item i
            JOIN m.lot l
            LEFT JOIN l.counterparty s
            WHERE m.organization.id = :organizationId
              AND m.movementDateTime < :periodEnd
              AND (:warehouseId IS NULL OR w.id = :warehouseId)
              AND (:itemId IS NULL OR i.id = :itemId)
              AND (:lotId IS NULL OR l.id = :lotId)
              AND (:supplierId IS NULL OR s.id = :supplierId)
            """;

    /**
     * Totals per warehouse and lot for the period [periodStart, periodEnd). Storno rows keep the
     * direction of the row they negate, so a reversed document nets to zero in its column.
     */
    @Query("SELECT new com.tarasantoniuk.finance.inventory.report.model.StockTotalsRow(" + LOT_COLUMNS + """
            ,
                SUM(CASE WHEN m.movementDateTime < :periodStart THEN m.quantity ELSE 0 END),
                SUM(CASE WHEN m.movementDateTime < :periodStart THEN m.cost ELSE 0 END),
                SUM(CASE WHEN m.movementDateTime >= :periodStart AND m.direction = :receipt THEN m.quantity ELSE 0 END),
                SUM(CASE WHEN m.movementDateTime >= :periodStart AND m.direction = :receipt THEN m.cost ELSE 0 END),
                SUM(CASE WHEN m.movementDateTime >= :periodStart AND m.direction = :issue THEN -m.quantity ELSE 0 END),
                SUM(CASE WHEN m.movementDateTime >= :periodStart AND m.direction = :issue THEN -m.cost ELSE 0 END))
            """ + MOVEMENTS_OF_FILTER + " GROUP BY " + LOT_COLUMNS)
    List<StockTotalsRow> findTotals(@Param("organizationId") Long organizationId,
                                    @Param("periodStart") LocalDateTime periodStart,
                                    @Param("periodEnd") LocalDateTime periodEnd,
                                    @Param("warehouseId") Long warehouseId,
                                    @Param("itemId") Long itemId,
                                    @Param("lotId") Long lotId,
                                    @Param("supplierId") Long supplierId,
                                    @Param("receipt") MovementDirection receipt,
                                    @Param("issue") MovementDirection issue);

    default List<StockTotalsRow> findTotals(Long organizationId, LocalDateTime periodStart,
                                            LocalDateTime periodEnd, StockFilter filter) {
        return findTotals(organizationId, periodStart, periodEnd, filter.warehouseId(), filter.itemId(),
                filter.lotId(), filter.supplierId(), MovementDirection.RECEIPT, MovementDirection.ISSUE);
    }

    default List<StockMovementRow> findMovements(Long organizationId, LocalDateTime periodStart,
                                                 LocalDateTime periodEnd, StockFilter filter) {
        return findMovements(organizationId, periodStart, periodEnd, filter.warehouseId(), filter.itemId(),
                filter.lotId(), filter.supplierId());
    }

    /**
     * Movements in [periodStart, periodEnd), oldest first.
     */
    @Query("SELECT new com.tarasantoniuk.finance.inventory.report.model.StockMovementRow(" + LOT_COLUMNS + """
            ,
                m.id, m.movementDateTime, m.direction, m.sourceDocumentType, m.sourceDocumentId,
                m.documentLabel, m.stornoOfId, m.quantity, m.cost)
            """ + MOVEMENTS_OF_FILTER + """
              AND m.movementDateTime >= :periodStart
            ORDER BY m.movementDateTime, m.id
            """)
    List<StockMovementRow> findMovements(@Param("organizationId") Long organizationId,
                                         @Param("periodStart") LocalDateTime periodStart,
                                         @Param("periodEnd") LocalDateTime periodEnd,
                                         @Param("warehouseId") Long warehouseId,
                                         @Param("itemId") Long itemId,
                                         @Param("lotId") Long lotId,
                                         @Param("supplierId") Long supplierId);

    @Query("""
            SELECT new com.tarasantoniuk.finance.inventory.report.model.StockQuantityRow(
                w.id, w.code, w.name, i.id, i.code, i.name, i.unitCode, SUM(b.quantity))
            FROM InventoryLotBalance b
            JOIN b.warehouse w
            JOIN b.item i
            WHERE b.organization.id = :organizationId
              AND (:warehouseId IS NULL OR w.id = :warehouseId)
              AND (:itemId IS NULL OR i.id = :itemId)
            GROUP BY w.id, w.code, w.name, i.id, i.code, i.name, i.unitCode
            """)
    List<StockQuantityRow> findOnHand(@Param("organizationId") Long organizationId,
                                      @Param("warehouseId") Long warehouseId,
                                      @Param("itemId") Long itemId);

    @Query("""
            SELECT new com.tarasantoniuk.finance.inventory.report.model.StockQuantityRow(
                w.id, w.code, w.name, i.id, i.code, i.name, i.unitCode, SUM(r.quantity))
            FROM InventoryReservation r
            JOIN r.warehouse w
            JOIN r.item i
            WHERE r.organization.id = :organizationId
              AND (:warehouseId IS NULL OR w.id = :warehouseId)
              AND (:itemId IS NULL OR i.id = :itemId)
            GROUP BY w.id, w.code, w.name, i.id, i.code, i.name, i.unitCode
            """)
    List<StockQuantityRow> findReserved(@Param("organizationId") Long organizationId,
                                        @Param("warehouseId") Long warehouseId,
                                        @Param("itemId") Long itemId);
}
