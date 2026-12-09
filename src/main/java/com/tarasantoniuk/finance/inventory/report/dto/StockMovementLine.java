package com.tarasantoniuk.finance.inventory.report.dto;

import com.tarasantoniuk.finance.inventory.stock.enums.MovementDirection;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "One stock movement. Quantity and cost are signed: positive in, negative out. "
        + "A storno row keeps the direction of the row it cancels")
public record StockMovementLine(Long id,
                                LocalDateTime dateTime,
                                StockWarehouse warehouse,
                                StockItem item,
                                StockLot lot,
                                MovementDirection direction,
                                String documentType,
                                Long documentId,
                                String documentLabel,
                                boolean storno,
                                BigDecimal quantity,
                                BigDecimal cost,
                                @Schema(description = "Cost / quantity, 4 decimals")
                                BigDecimal unitCost,
                                @Schema(description = "What is left of the lot in the warehouse after this movement")
                                BigDecimal lotBalanceQuantity,
                                BigDecimal lotBalanceCost) {
}
