package com.tarasantoniuk.finance.inventory.transfer.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record StockTransferRequest(
        @Schema(description = "Required for ADMIN, defaults to the caller's organization otherwise")
        Long organizationId,
        @Schema(description = "Active warehouse of the organization the goods leave", example = "1")
        @NotNull
        Long sourceWarehouseId,
        @Schema(description = "Another active warehouse of the organization the goods arrive in", example = "2")
        @NotNull
        Long targetWarehouseId,
        @Schema(example = "2026-12-09")
        @NotNull
        LocalDate transferDate,
        @Schema(description = "Moment the goods move; defaults to the start of the transfer date")
        LocalDateTime postingDateTime,
        @Size(max = 500)
        String note,
        @NotEmpty @Size(max = 500) @Valid
        List<StockTransferLineRequest> lines
) {
}
