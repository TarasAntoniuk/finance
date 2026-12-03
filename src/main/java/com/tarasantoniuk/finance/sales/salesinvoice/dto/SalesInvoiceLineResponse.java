package com.tarasantoniuk.finance.sales.salesinvoice.dto;

import com.tarasantoniuk.finance.core.item.enums.VatCategory;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

public record SalesInvoiceLineResponse(
        int lineNumber,
        Long itemId,
        String itemCode,
        String itemName,
        String description,
        BigDecimal quantity,
        String unitCode,
        BigDecimal unitPriceNet,
        BigDecimal lineNet,
        VatCategory vatCategory,
        BigDecimal vatRate,
        @Schema(description = "Cost of the goods the line issued FIFO, in the accounting currency; null for services and drafts")
        BigDecimal costOfGoods
) {
}
