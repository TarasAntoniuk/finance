package com.tarasantoniuk.finance.core.contract.controller;

import com.tarasantoniuk.finance.common.dto.PageResponse;
import com.tarasantoniuk.finance.core.contract.dto.ContractRequest;
import com.tarasantoniuk.finance.core.contract.dto.ContractResponse;
import com.tarasantoniuk.finance.core.contract.enums.ContractType;
import com.tarasantoniuk.finance.core.contract.service.ContractService;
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
@RequestMapping("/api/contracts")
@Validated
@Tag(name = "Core - Contract", description = "Contracts with suppliers and customers; counterparty settlements are kept per contract")
public class ContractController {

    private static final int MAX_PAGE_SIZE = 500;

    private final ContractService contractService;

    public ContractController(ContractService contractService) {
        this.contractService = contractService;
    }

    @PostMapping
    @Operation(summary = "Create contract")
    @ApiResponse(responseCode = "201", description = "Created")
    @ApiResponse(responseCode = "409", description = "The number is already used for this counterparty")
    public ResponseEntity<ContractResponse> create(@Valid @RequestBody ContractRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(contractService.create(request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get contract by ID")
    public ResponseEntity<ContractResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(contractService.getById(id));
    }

    @GetMapping
    @Operation(summary = "Search contracts", description = "Scoped to the caller's organization, sorted by contract date")
    public ResponseEntity<PageResponse<ContractResponse>> search(
            @RequestParam(required = false) Long counterpartyId,
            @RequestParam(required = false) ContractType type,
            @Parameter(description = "Only active contracts") @RequestParam(defaultValue = "false") boolean activeOnly,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(MAX_PAGE_SIZE) int size) {
        return ResponseEntity.ok(contractService.search(counterpartyId, type, activeOnly, page, size));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update contract", description = "Number, date and description only; counterparty, type and currency are fixed")
    @ApiResponse(responseCode = "409", description = "The new number is already used for this counterparty")
    public ResponseEntity<ContractResponse> update(@PathVariable Long id, @Valid @RequestBody ContractRequest request) {
        return ResponseEntity.ok(contractService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete contract", description = "ADMIN only. Refused while documents reference it; deactivate it instead")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @ApiResponse(responseCode = "409", description = "Documents or settlements reference the contract")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        contractService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/activate")
    @Operation(summary = "Activate contract")
    public ResponseEntity<ContractResponse> activate(@PathVariable Long id) {
        return ResponseEntity.ok(contractService.setActive(id, true));
    }

    @PatchMapping("/{id}/deactivate")
    @Operation(summary = "Deactivate contract", description = "New documents can no longer use it; posted documents keep it")
    public ResponseEntity<ContractResponse> deactivate(@PathVariable Long id) {
        return ResponseEntity.ok(contractService.setActive(id, false));
    }
}
