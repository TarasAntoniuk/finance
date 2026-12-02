package com.tarasantoniuk.finance.core.contract.dto;

import com.tarasantoniuk.finance.core.contract.enums.ContractType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

@Schema(description = "Contract with a supplier or a customer")
public record ContractRequest(
        @Schema(description = "Organization; defaults to the caller's active organization", example = "1")
        Long organizationId,
        @Schema(description = "Counterparty; cannot change after creation", example = "7")
        @NotNull Long counterpartyId,
        @Schema(description = "SUPPLIER for purchases and supplier payments, CUSTOMER for sales and customer receipts; cannot change after creation", example = "SUPPLIER")
        @NotNull ContractType type,
        @Schema(description = "Contract number, unique per organization and counterparty", example = "2026/15")
        @NotBlank @Size(max = 50) String number,
        @Schema(description = "Date the contract was signed", example = "2026-01-10")
        @NotNull LocalDate contractDate,
        @Schema(description = "Optional fixed currency; documents in another currency are refused. Cannot change after creation", example = "2")
        Long currencyId,
        @Size(max = 1000) String description
) {
}
