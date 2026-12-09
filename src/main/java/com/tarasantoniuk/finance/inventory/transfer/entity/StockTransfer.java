package com.tarasantoniuk.finance.inventory.transfer.entity;

import com.tarasantoniuk.finance.common.document.entity.BaseDocument;
import com.tarasantoniuk.finance.inventory.warehouse.entity.Warehouse;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Moves goods between two warehouses of one organization. Posting moves the lots; unposting moves them back.
 */
@Entity
@Table(name = "stock_transfers",
        indexes = @Index(name = "idx_stock_transfer_org_date", columnList = "organization_id, transaction_date_time"))
public class StockTransfer extends BaseDocument {

    public static final String DOCUMENT_TYPE = "StockTransfer";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "source_warehouse_id", nullable = false)
    private Warehouse sourceWarehouse;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "target_warehouse_id", nullable = false)
    private Warehouse targetWarehouse;

    @Column(name = "transfer_date", nullable = false)
    private LocalDate transferDate;

    @OneToMany(mappedBy = "transfer", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNumber ASC")
    private List<StockTransferLine> lines = new ArrayList<>();

    /**
     * Replaces all lines and numbers them from 1.
     */
    public void replaceLines(List<StockTransferLine> newLines) {
        lines.clear();
        int lineNumber = 1;
        for (StockTransferLine line : newLines) {
            line.setTransfer(this);
            line.setLineNumber(lineNumber++);
            lines.add(line);
        }
    }

    /**
     * Cost of the goods moved while posted; null for a draft.
     */
    public BigDecimal totalCost() {
        if (lines.isEmpty() || lines.stream().anyMatch(line -> line.getCost() == null)) {
            return null;
        }
        return lines.stream().map(StockTransferLine::getCost).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public Long getId() {
        return id;
    }

    public Warehouse getSourceWarehouse() {
        return sourceWarehouse;
    }

    public void setSourceWarehouse(Warehouse sourceWarehouse) {
        this.sourceWarehouse = sourceWarehouse;
    }

    public Warehouse getTargetWarehouse() {
        return targetWarehouse;
    }

    public void setTargetWarehouse(Warehouse targetWarehouse) {
        this.targetWarehouse = targetWarehouse;
    }

    public LocalDate getTransferDate() {
        return transferDate;
    }

    public void setTransferDate(LocalDate transferDate) {
        this.transferDate = transferDate;
    }

    public List<StockTransferLine> getLines() {
        return Collections.unmodifiableList(lines);
    }
}
