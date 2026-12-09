package com.tarasantoniuk.finance.purchase.purchaseorder.dto;

import com.tarasantoniuk.finance.core.invoice.entity.VatBreakdown;
import com.tarasantoniuk.finance.purchase.purchaseorder.enums.PurchaseOrderStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record PurchaseOrderResponse(
        Long id,
        Long organizationId,
        Long supplierId,
        String supplierName,
        Long contractId,
        String contractNumber,
        Long currencyId,
        String currencyCode,
        Long warehouseId,
        String warehouseCode,
        String warehouseName,
        LocalDate orderDate,
        LocalDate deliveryDate,
        String note,
        PurchaseOrderStatus status,
        LocalDateTime confirmedAt,
        BigDecimal totalNet,
        BigDecimal totalVat,
        BigDecimal totalGross,
        List<VatBreakdown> vatBreakdown,
        List<PurchaseOrderLineResponse> lines
) {
}
