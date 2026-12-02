package com.tarasantoniuk.finance.settlement.dto;

import com.tarasantoniuk.finance.core.contract.enums.ContractType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "Balance of one contract and the settlement documents that make it up")
public record ContractBalance(
        Long contractId,
        String contractNumber,
        ContractType contractType,
        @Schema(description = "Positive: we owe the counterparty; negative: the counterparty owes us", example = "1200.00")
        BigDecimal balance,
        @Schema(description = "Unpaid amount of invoices past their due date")
        BigDecimal overdue,
        @Schema(description = "Open invoices and prepayments, oldest due date first")
        List<OpenItemResponse> documents
) {
}
