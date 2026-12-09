package com.tarasantoniuk.finance.inventory.transfer.controller;

import com.tarasantoniuk.finance.common.document.enums.DocumentStatus;
import com.tarasantoniuk.finance.common.dto.PageResponse;
import com.tarasantoniuk.finance.inventory.transfer.dto.StockTransferRequest;
import com.tarasantoniuk.finance.inventory.transfer.dto.StockTransferResponse;
import com.tarasantoniuk.finance.inventory.transfer.dto.StockTransferSummary;
import com.tarasantoniuk.finance.inventory.transfer.service.StockTransferService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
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

@RestController
@RequestMapping("/api/inventory/transfers")
@Validated
@Tag(name = "Inventory - Transfer", description = "Moves lots between warehouses of one organization at the cost they carry")
public class StockTransferController {

    private static final int MAX_PAGE_SIZE = 500;

    private final StockTransferService transferService;

    public StockTransferController(StockTransferService transferService) {
        this.transferService = transferService;
    }

    @PostMapping
    @Operation(summary = "Create a draft transfer",
            description = "Both warehouses must be active warehouses of the organization. A line may name a lot of its item; without one the oldest lots move first.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
                    mediaType = "application/json",
                    examples = @ExampleObject(name = "Two laptops of one lot", value = """
                            {
                              "sourceWarehouseId": 1,
                              "targetWarehouseId": 2,
                              "transferDate": "2026-12-09",
                              "lines": [
                                { "itemId": 4, "lotId": 12, "quantity": 2 },
                                { "itemId": 5, "quantity": 10 }
                              ]
                            }"""))))
    @ApiResponse(responseCode = "201", description = "Draft created")
    public ResponseEntity<StockTransferResponse> create(@Valid @RequestBody StockTransferRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(transferService.create(request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a transfer with its lines")
    public ResponseEntity<StockTransferResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(transferService.getById(id));
    }

    @GetMapping
    @Operation(summary = "Search transfers", description = "Newest transfer date first; warehouseId matches source or target")
    public ResponseEntity<PageResponse<StockTransferSummary>> search(
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) DocumentStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(MAX_PAGE_SIZE) int size) {
        return ResponseEntity.ok(transferService.search(warehouseId, status, page, size));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a draft transfer", description = "Replaces header and lines")
    @ApiResponse(responseCode = "409", description = "Not a DRAFT")
    public ResponseEntity<StockTransferResponse> update(@PathVariable Long id,
                                                        @Valid @RequestBody StockTransferRequest request) {
        return ResponseEntity.ok(transferService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a draft transfer", description = "ADMIN only")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @ApiResponse(responseCode = "409", description = "Not a DRAFT")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        transferService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/post")
    @Operation(summary = "Post: move the goods",
            description = """
                    DRAFT → POSTED. Lines with a lot take from that lot first; the others take the oldest lots that were
                    in the source warehouse at the transfer date. Each lot arrives in the target warehouse as the same
                    lot at the cost it carried. Goods reserved by draft sales invoices in the source cannot be moved.""")
    @ApiResponse(responseCode = "409", description = "Not a DRAFT")
    @ApiResponse(responseCode = "422", description = "Not enough free stock, or the lot has too little left in the source warehouse")
    public ResponseEntity<StockTransferResponse> post(@PathVariable Long id) {
        return ResponseEntity.ok(transferService.post(id));
    }

    @PostMapping("/{id}/unpost")
    @Operation(summary = "Unpost: move the goods back",
            description = "POSTED → DRAFT. Refused while the target warehouse has already issued or moved on the goods, or its drafts reserved them.")
    @ApiResponse(responseCode = "409", description = "Not POSTED, or the goods have left the target warehouse")
    public ResponseEntity<StockTransferResponse> unpost(@PathVariable Long id) {
        return ResponseEntity.ok(transferService.unpost(id));
    }
}
