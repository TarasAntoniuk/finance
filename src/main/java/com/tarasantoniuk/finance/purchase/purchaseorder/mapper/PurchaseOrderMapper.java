package com.tarasantoniuk.finance.purchase.purchaseorder.mapper;

import com.tarasantoniuk.finance.inventory.warehouse.entity.Warehouse;
import com.tarasantoniuk.finance.purchase.purchaseorder.dto.IncomingGoodsLine;
import com.tarasantoniuk.finance.purchase.purchaseorder.dto.PurchaseOrderLineResponse;
import com.tarasantoniuk.finance.purchase.purchaseorder.dto.PurchaseOrderResponse;
import com.tarasantoniuk.finance.purchase.purchaseorder.dto.PurchaseOrderSummary;
import com.tarasantoniuk.finance.purchase.purchaseorder.entity.PurchaseOrder;
import com.tarasantoniuk.finance.purchase.purchaseorder.entity.PurchaseOrderLine;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;

@Component
public class PurchaseOrderMapper {

    /**
     * @param received what posted invoices received, by order line id; lines without receipts are absent
     */
    public PurchaseOrderResponse toResponse(PurchaseOrder order, Map<Long, BigDecimal> received) {
        Warehouse warehouse = order.getWarehouse();
        return new PurchaseOrderResponse(
                order.getId(),
                order.getOrganization().getId(),
                order.getSupplier().getId(),
                order.getSupplier().getName(),
                order.getContract().getId(),
                order.getContract().getNumber(),
                order.getCurrency().getId(),
                order.getCurrency().getCode(),
                warehouse != null ? warehouse.getId() : null,
                warehouse != null ? warehouse.getCode() : null,
                warehouse != null ? warehouse.getName() : null,
                order.getOrderDate(),
                order.getDeliveryDate(),
                order.getDescription(),
                order.getStatus(),
                order.getConfirmedAt(),
                order.getTotalNet(),
                order.getTotalVat(),
                order.getTotalGross(),
                order.vatBreakdown(),
                order.getLines().stream()
                        .map(line -> toLineResponse(line, received.getOrDefault(line.getId(), BigDecimal.ZERO)))
                        .toList());
    }

    public PurchaseOrderSummary toSummary(PurchaseOrder order) {
        return new PurchaseOrderSummary(
                order.getId(),
                order.getOrganization().getId(),
                order.getSupplier().getId(),
                order.getSupplier().getName(),
                order.getContract().getNumber(),
                order.getCurrency().getCode(),
                order.getOrderDate(),
                order.getDeliveryDate(),
                order.getWarehouse() != null ? order.getWarehouse().getName() : null,
                order.getStatus(),
                order.getTotalGross());
    }

    /**
     * @param line a goods line of a confirmed order, so it always has a warehouse
     */
    public IncomingGoodsLine toIncoming(PurchaseOrderLine line, BigDecimal received) {
        PurchaseOrder order = line.getOrder();
        Warehouse warehouse = line.expectedIn();
        return new IncomingGoodsLine(
                order.getId(),
                line.getId(),
                order.getOrderDate(),
                order.getSupplier().getId(),
                order.getSupplier().getName(),
                warehouse.getId(),
                warehouse.getCode(),
                warehouse.getName(),
                line.getItem().getId(),
                line.getItem().getCode(),
                line.getItem().getName(),
                line.getUnitCode(),
                line.expectedOn(),
                line.getQuantity(),
                received,
                remaining(line, received),
                line.getUnitPriceNet(),
                order.getCurrency().getCode());
    }

    public static BigDecimal remaining(PurchaseOrderLine line, BigDecimal received) {
        return line.getQuantity().subtract(received).max(BigDecimal.ZERO);
    }

    private PurchaseOrderLineResponse toLineResponse(PurchaseOrderLine line, BigDecimal received) {
        Warehouse expectedIn = line.expectedIn();
        return new PurchaseOrderLineResponse(
                line.getId(),
                line.getLineNumber(),
                line.getItem().getId(),
                line.getItem().getCode(),
                line.getItem().getName(),
                line.isGoods(),
                line.getDescription(),
                line.getQuantity(),
                line.getUnitCode(),
                line.getUnitPriceNet(),
                line.getLineNet(),
                line.getVatCategory(),
                line.getVatRate(),
                line.getDeliveryDate(),
                line.getWarehouse() != null ? line.getWarehouse().getId() : null,
                line.expectedOn(),
                expectedIn != null ? expectedIn.getId() : null,
                expectedIn != null ? expectedIn.getCode() : null,
                expectedIn != null ? expectedIn.getName() : null,
                received,
                remaining(line, received));
    }
}
