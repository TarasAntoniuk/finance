package com.tarasantoniuk.finance.inventory.warehouse.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Warehouse of an organization")
public record WarehouseRequest(
        @Schema(description = "Organization; required for ADMIN, defaults to the caller's organization otherwise. Cannot change after creation", example = "1")
        Long organizationId,
        @Schema(description = "Code, unique per organization", example = "MAIN")
        @NotBlank @Size(max = 50) String code,
        @Schema(example = "Main warehouse")
        @NotBlank @Size(max = 255) String name,
        @Size(max = 500) String address
) {
}
