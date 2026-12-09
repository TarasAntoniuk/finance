package com.tarasantoniuk.finance.sales.salesinvoice.dto;

import com.tarasantoniuk.finance.common.document.enums.DocumentStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;

public record SalesInvoiceSummary(
        Long id,
        Long organizationId,
        Long customerId,
        String customerName,
        Long contractId,
        String contractNumber,
        String number,
        LocalDate issueDate,
        LocalDate dueDate,
        String currencyCode,
        DocumentStatus status,
        BigDecimal totalGross,
        Long warehouseId,
        @Schema(description = "True while the draft holds its goods in the warehouse")
        boolean reserved
) {
}
