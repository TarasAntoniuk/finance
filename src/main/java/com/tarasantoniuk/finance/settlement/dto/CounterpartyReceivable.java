package com.tarasantoniuk.finance.settlement.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@Schema(description = "What one customer owes the organization in one currency (CUSTOMER contracts)")
public record CounterpartyReceivable(
        Long organizationId,
        Long counterpartyId,
        String counterpartyName,
        String currencyCode,
        @Schema(description = "Net open amount: positive = the customer owes, negative = the customer paid in advance")
        BigDecimal balance,
        @Schema(description = "Unpaid amount of invoices past their due date")
        BigDecimal overdue,
        @Schema(description = "Number of open invoices and prepayments")
        Long openItems
) {
}
