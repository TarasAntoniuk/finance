package com.tarasantoniuk.finance.settlement.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "Net balance with one counterparty in one currency, broken down by contract and settlement document")
public record CounterpartyBalance(
        Long organizationId,
        Long counterpartyId,
        String counterpartyName,
        String currencyCode,
        @Schema(description = "Sum over all contracts: positive: we owe; negative: the counterparty owes us", example = "800.00")
        BigDecimal balance,
        @Schema(description = "Unpaid amount of invoices past their due date")
        BigDecimal overdue,
        List<ContractBalance> contracts
) {
}
