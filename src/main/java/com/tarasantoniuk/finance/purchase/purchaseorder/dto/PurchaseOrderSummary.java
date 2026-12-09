package com.tarasantoniuk.finance.purchase.purchaseorder.dto;

import com.tarasantoniuk.finance.purchase.purchaseorder.enums.PurchaseOrderStatus;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PurchaseOrderSummary(
        Long id,
        Long organizationId,
        Long supplierId,
        String supplierName,
        String contractNumber,
        String currencyCode,
        LocalDate orderDate,
        LocalDate deliveryDate,
        String warehouseName,
        PurchaseOrderStatus status,
        BigDecimal totalGross
) {
}
