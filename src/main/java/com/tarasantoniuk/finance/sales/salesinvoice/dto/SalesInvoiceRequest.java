package com.tarasantoniuk.finance.sales.salesinvoice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "Sales invoice issued to a customer (fields follow EN 16931 business terms). The number is assigned on posting.")
public record SalesInvoiceRequest(
        @Schema(description = "Seller organization; required for ADMIN, defaults to the caller's organization otherwise")
        Long organizationId,
        @NotNull
        Long customerId,
        @Schema(description = "BT-12, an active CUSTOMER contract with this customer; settlements are kept per contract", example = "5")
        @NotNull
        Long contractId,
        @Schema(description = "BT-2; its year selects the number series", example = "2026-12-01")
        @NotNull
        LocalDate issueDate,
        @Schema(description = "BT-9; customer receipts settle invoices with the earliest due date first", example = "2026-12-31")
        LocalDate dueDate,
        @Schema(description = "Accounting date of the receivable; defaults to the start of the issue date")
        LocalDateTime postingDateTime,
        @Schema(description = "BT-5")
        @NotNull
        Long currencyId,
        @Schema(description = "Active warehouse of the organization the goods lines are issued from; required when a line has a GOODS item", example = "1")
        Long warehouseId,
        @Schema(description = "BT-10, the customer's reference such as a purchase order number")
        @Size(max = 100)
        String buyerReference,
        @Schema(description = "BT-22")
        @Size(max = 500)
        String note,
        @NotEmpty @Size(max = 500) @Valid
        List<SalesInvoiceLineRequest> lines
) {
}
