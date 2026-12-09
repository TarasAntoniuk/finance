package com.tarasantoniuk.finance.purchase.purchaseorder.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Goods of a confirmed order line not received yet")
public record IncomingGoodsLine(
        Long orderId,
        Long orderLineId,
        LocalDate orderDate,
        Long supplierId,
        String supplierName,
        Long warehouseId,
        String warehouseCode,
        String warehouseName,
        Long itemId,
        String itemCode,
        String itemName,
        String unitCode,
        LocalDate deliveryDate,
        BigDecimal orderedQuantity,
        BigDecimal receivedQuantity,
        BigDecimal remainingQuantity,
        BigDecimal unitPriceNet,
        String currencyCode
) {
}
