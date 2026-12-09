package com.tarasantoniuk.finance.inventory.transfer.mapper;

import com.tarasantoniuk.finance.inventory.transfer.dto.StockTransferLineResponse;
import com.tarasantoniuk.finance.inventory.transfer.dto.StockTransferResponse;
import com.tarasantoniuk.finance.inventory.transfer.dto.StockTransferSummary;
import com.tarasantoniuk.finance.inventory.transfer.entity.StockTransfer;
import com.tarasantoniuk.finance.inventory.transfer.entity.StockTransferLine;
import org.springframework.stereotype.Component;

@Component
public class StockTransferMapper {

    public StockTransferResponse toResponse(StockTransfer transfer) {
        return new StockTransferResponse(
                transfer.getId(),
                transfer.getOrganization().getId(),
                transfer.getSourceWarehouse().getId(),
                transfer.getSourceWarehouse().getCode(),
                transfer.getSourceWarehouse().getName(),
                transfer.getTargetWarehouse().getId(),
                transfer.getTargetWarehouse().getCode(),
                transfer.getTargetWarehouse().getName(),
                transfer.getTransferDate(),
                transfer.getTransactionDateTime(),
                transfer.getDescription(),
                transfer.getStatus(),
                transfer.getPostedAt(),
                transfer.totalCost(),
                transfer.getLines().stream().map(StockTransferMapper::toLineResponse).toList());
    }

    public StockTransferSummary toSummary(StockTransfer transfer) {
        return new StockTransferSummary(
                transfer.getId(),
                transfer.getOrganization().getId(),
                transfer.getSourceWarehouse().getId(),
                transfer.getSourceWarehouse().getName(),
                transfer.getTargetWarehouse().getId(),
                transfer.getTargetWarehouse().getName(),
                transfer.getTransferDate(),
                transfer.getDescription(),
                transfer.getStatus());
    }

    private static StockTransferLineResponse toLineResponse(StockTransferLine line) {
        return new StockTransferLineResponse(
                line.getLineNumber(),
                line.getItem().getId(),
                line.getItem().getCode(),
                line.getItem().getName(),
                line.getItem().getUnitCode(),
                line.getLot() != null ? line.getLot().getId() : null,
                line.getLot() != null ? line.getLot().getLabel() : null,
                line.getQuantity(),
                line.getCost());
    }
}
