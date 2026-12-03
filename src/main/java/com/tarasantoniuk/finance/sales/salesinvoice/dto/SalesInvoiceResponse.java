package com.tarasantoniuk.finance.sales.salesinvoice.dto;

import com.tarasantoniuk.finance.common.document.enums.DocumentStatus;
import com.tarasantoniuk.finance.core.invoice.entity.VatBreakdown;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record SalesInvoiceResponse(
        Long id,
        Long organizationId,
        Long customerId,
        String customerName,
        Long contractId,
        String contractNumber,
        @Schema(description = "BT-1; null until the first posting, kept after unposting", example = "SI-2026-00001")
        String number,
        LocalDate issueDate,
        LocalDate dueDate,
        LocalDateTime postingDateTime,
        String currencyCode,
        Long warehouseId,
        String warehouseName,
        String buyerReference,
        String note,
        DocumentStatus status,
        LocalDateTime postedAt,
        BigDecimal totalNet,
        BigDecimal totalVat,
        BigDecimal totalGross,
        @Schema(description = "Cost of the goods issued, in the accounting currency; null unless posted with goods lines")
        BigDecimal costOfGoods,
        @Schema(description = "The draft holds its goods lines in the warehouse")
        boolean reserved,
        List<VatBreakdown> vatBreakdown,
        List<SalesInvoiceLineResponse> lines
) {
}
