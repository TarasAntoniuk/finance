package com.tarasantoniuk.finance.purchase.purchaseorder.controller;

import com.tarasantoniuk.finance.common.dto.PageResponse;
import com.tarasantoniuk.finance.purchase.purchaseorder.dto.IncomingGoodsLine;
import com.tarasantoniuk.finance.purchase.purchaseorder.dto.PurchaseOrderRequest;
import com.tarasantoniuk.finance.purchase.purchaseorder.dto.PurchaseOrderResponse;
import com.tarasantoniuk.finance.purchase.purchaseorder.dto.PurchaseOrderSummary;
import com.tarasantoniuk.finance.purchase.purchaseorder.enums.PurchaseOrderStatus;
import com.tarasantoniuk.finance.purchase.purchaseorder.service.PurchaseOrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/purchase-orders")
@Validated
@Tag(name = "Purchase - Order", description = "Orders to suppliers and the goods they bring")
public class PurchaseOrderController {

    private static final int MAX_PAGE_SIZE = 500;

    private final PurchaseOrderService orderService;

    public PurchaseOrderController(PurchaseOrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @Operation(summary = "Create a draft purchase order",
            description = "Lines take the order's delivery date and warehouse unless they name their own.")
    @ApiResponse(responseCode = "201", description = "Draft created")
    public ResponseEntity<PurchaseOrderResponse> create(@Valid @RequestBody PurchaseOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(orderService.create(request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a purchase order with lines and what was received")
    public ResponseEntity<PurchaseOrderResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(orderService.getById(id));
    }

    @GetMapping
    @Operation(summary = "Search purchase orders", description = "Newest order date first")
    public ResponseEntity<PageResponse<PurchaseOrderSummary>> search(
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) PurchaseOrderStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(MAX_PAGE_SIZE) int size) {
        return ResponseEntity.ok(orderService.search(supplierId, status, page, size));
    }

    @GetMapping("/incoming")
    @Operation(summary = "Goods expected from confirmed orders",
            description = "Lines not received in full, soonest delivery first. ADMIN without organizationId sees all organizations.")
    public ResponseEntity<List<IncomingGoodsLine>> incoming(
            @RequestParam(required = false) Long organizationId,
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) Long itemId) {
        return ResponseEntity.ok(orderService.incoming(organizationId, warehouseId, itemId));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a draft purchase order", description = "Replaces header and lines")
    @ApiResponse(responseCode = "409", description = "Not a DRAFT")
    public ResponseEntity<PurchaseOrderResponse> update(@PathVariable Long id,
                                                        @Valid @RequestBody PurchaseOrderRequest request) {
        return ResponseEntity.ok(orderService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a draft purchase order", description = "ADMIN only")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @ApiResponse(responseCode = "409", description = "Not a DRAFT")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        orderService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/confirm")
    @Operation(summary = "Confirm: fix prices and delivery dates",
            description = "DRAFT → CONFIRMED. Goods lines need an active warehouse. The goods are expected until invoices receive them.")
    @ApiResponse(responseCode = "409", description = "Not a DRAFT")
    public ResponseEntity<PurchaseOrderResponse> confirm(@PathVariable Long id) {
        return ResponseEntity.ok(orderService.confirm(id));
    }

    @PostMapping("/{id}/unconfirm")
    @Operation(summary = "Return a confirmed order to draft", description = "CONFIRMED → DRAFT. Refused once purchase invoices refer to it.")
    @ApiResponse(responseCode = "409", description = "Not CONFIRMED, or purchase invoices refer to the order")
    public ResponseEntity<PurchaseOrderResponse> unconfirm(@PathVariable Long id) {
        return ResponseEntity.ok(orderService.unconfirm(id));
    }

    @PostMapping("/{id}/close")
    @Operation(summary = "Close: stop expecting what was not received", description = "CONFIRMED → CLOSED")
    @ApiResponse(responseCode = "409", description = "Not CONFIRMED")
    public ResponseEntity<PurchaseOrderResponse> close(@PathVariable Long id) {
        return ResponseEntity.ok(orderService.close(id));
    }

    @PostMapping("/{id}/reopen")
    @Operation(summary = "Reopen a closed order", description = "CLOSED → CONFIRMED")
    @ApiResponse(responseCode = "409", description = "Not CLOSED")
    public ResponseEntity<PurchaseOrderResponse> reopen(@PathVariable Long id) {
        return ResponseEntity.ok(orderService.reopen(id));
    }
}
