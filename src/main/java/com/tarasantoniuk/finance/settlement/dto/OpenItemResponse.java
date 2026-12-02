package com.tarasantoniuk.finance.settlement.dto;

import com.tarasantoniuk.finance.core.contract.enums.ContractType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "An unpaid invoice or an unused prepayment")
public record OpenItemResponse(
        @Schema(description = "PurchaseInvoice for an invoice, BankPayment for a prepayment", example = "PurchaseInvoice")
        String documentType,
        Long documentId,
        Long contractId,
        @Schema(example = "2026/15")
        String contractNumber,
        ContractType contractType,
        @Schema(example = "UAH")
        String currencyCode,
        LocalDate documentDate,
        @Schema(description = "Empty for prepayments")
        LocalDate dueDate,
        @Schema(description = "Positive: still owed on the invoice; negative: prepayment not yet used", example = "1200.00")
        BigDecimal openAmount,
        @Schema(description = "Unpaid and past its due date")
        boolean overdue
) {
}
