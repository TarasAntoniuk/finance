package com.tarasantoniuk.finance.inventory.warehouse.controller;

import com.tarasantoniuk.finance.common.dto.PageResponse;
import com.tarasantoniuk.finance.inventory.warehouse.dto.WarehouseRequest;
import com.tarasantoniuk.finance.inventory.warehouse.dto.WarehouseResponse;
import com.tarasantoniuk.finance.inventory.warehouse.service.WarehouseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/warehouses")
@Validated
@Tag(name = "Inventory - Warehouse", description = "Warehouses of an organization; stock is kept per warehouse")
public class WarehouseController {

    private static final int MAX_PAGE_SIZE = 500;

    private final WarehouseService warehouseService;

    public WarehouseController(WarehouseService warehouseService) {
        this.warehouseService = warehouseService;
    }

    @PostMapping
    @Operation(summary = "Create warehouse")
    @ApiResponse(responseCode = "201", description = "Created")
    @ApiResponse(responseCode = "409", description = "The code is already used in the organization")
    public ResponseEntity<WarehouseResponse> create(@Valid @RequestBody WarehouseRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(warehouseService.create(request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get warehouse by ID")
    public ResponseEntity<WarehouseResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(warehouseService.getById(id));
    }

    @GetMapping
    @Operation(summary = "Search warehouses", description = "Scoped to the caller's organization, sorted by code")
    public ResponseEntity<PageResponse<WarehouseResponse>> search(
            @Parameter(description = "Only active warehouses") @RequestParam(defaultValue = "false") boolean activeOnly,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(MAX_PAGE_SIZE) int size) {
        return ResponseEntity.ok(warehouseService.search(activeOnly, page, size));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update warehouse", description = "Code, name and address; the organization is fixed")
    @ApiResponse(responseCode = "409", description = "The new code is already used in the organization")
    public ResponseEntity<WarehouseResponse> update(@PathVariable Long id, @Valid @RequestBody WarehouseRequest request) {
        return ResponseEntity.ok(warehouseService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete warehouse", description = "ADMIN only. Refused while documents or stock movements reference it; deactivate it instead")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @ApiResponse(responseCode = "409", description = "Documents or stock movements reference the warehouse")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        warehouseService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/activate")
    @Operation(summary = "Activate warehouse")
    public ResponseEntity<WarehouseResponse> activate(@PathVariable Long id) {
        return ResponseEntity.ok(warehouseService.setActive(id, true));
    }

    @PatchMapping("/{id}/deactivate")
    @Operation(summary = "Deactivate warehouse", description = "New documents can no longer use it; posted documents keep it")
    public ResponseEntity<WarehouseResponse> deactivate(@PathVariable Long id) {
        return ResponseEntity.ok(warehouseService.setActive(id, false));
    }
}
