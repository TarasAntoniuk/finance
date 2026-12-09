package com.tarasantoniuk.finance.purchase.purchaseorder.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "Order to a supplier")
public record PurchaseOrderRequest(
        @Schema(description = "Buyer organization; required for ADMIN, defaults to the caller's organization otherwise")
        Long organizationId,

        @NotNull
        Long supplierId,

        @Schema(description = "An active SUPPLIER contract with this supplier, in the order currency", example = "3")
        @NotNull
        Long contractId,

        @NotNull
        Long currencyId,

        @Schema(example = "2026-12-09")
        @NotNull
        LocalDate orderDate,

        @Schema(description = "When the goods are expected, unless a line names its own date", example = "2026-12-20")
        @NotNull
        LocalDate deliveryDate,

        @Schema(description = "Active warehouse of the organization where goods are expected, unless a line names its own; "
                + "every goods line needs one to confirm", example = "1")
        Long warehouseId,

        @Size(max = 500)
        String note,

        @NotEmpty @Size(max = 500) @Valid
        List<PurchaseOrderLineRequest> lines
) {
}
