package com.tarasantoniuk.finance.sales.salesinvoice.dto;

import com.tarasantoniuk.finance.core.item.enums.VatCategory;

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
        BigDecimal vatRate
) {
}
