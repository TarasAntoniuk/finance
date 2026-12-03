package com.tarasantoniuk.finance.sales.salesinvoice.controller;

import com.tarasantoniuk.finance.common.document.enums.DocumentStatus;
import com.tarasantoniuk.finance.common.dto.PageResponse;
import com.tarasantoniuk.finance.sales.salesinvoice.dto.SalesInvoiceRequest;
import com.tarasantoniuk.finance.sales.salesinvoice.dto.SalesInvoiceResponse;
import com.tarasantoniuk.finance.sales.salesinvoice.dto.SalesInvoiceSummary;
import com.tarasantoniuk.finance.sales.salesinvoice.service.SalesInvoiceService;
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
@RequestMapping("/api/sales-invoices")
@Validated
@Tag(name = "Sales - Invoice", description = "Invoices issued to customers for goods and services provided (EN 16931 fields)")
public class SalesInvoiceController {

    private static final int MAX_PAGE_SIZE = 500;

    private final SalesInvoiceService invoiceService;

    public SalesInvoiceController(SalesInvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @PostMapping
    @Operation(summary = "Create a draft sales invoice",
            description = """
                    Totals (BT-109/110/112) and the VAT breakdown (BG-23) are computed from the lines; VAT is rounded
                    once per category and rate. Unit code and VAT default to the item's values when omitted.
                    The number is assigned on posting.""",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
                    mediaType = "application/json",
                    examples = @ExampleObject(name = "Consulting hours", value = """
                            {
                              "customerId": 9,
                              "contractId": 5,
                              "issueDate": "2026-12-01",
                              "dueDate": "2026-12-31",
                              "currencyId": 1,
                              "buyerReference": "PO-77",
                              "note": "December consulting",
                              "lines": [
                                { "itemId": 3, "quantity": 8, "unitPriceNet": 60.00 }
                              ]
                            }"""))))
    @ApiResponse(responseCode = "201", description = "Draft created")
    public ResponseEntity<SalesInvoiceResponse> create(@Valid @RequestBody SalesInvoiceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(invoiceService.create(request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get sales invoice with lines and VAT breakdown")
    public ResponseEntity<SalesInvoiceResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(invoiceService.getById(id));
    }

    @GetMapping
    @Operation(summary = "Search sales invoices", description = "Newest issue date first")
    public ResponseEntity<PageResponse<SalesInvoiceSummary>> search(
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) DocumentStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(MAX_PAGE_SIZE) int size) {
        return ResponseEntity.ok(invoiceService.search(customerId, status, page, size));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a draft sales invoice", description = "Replaces header and lines; an issued number is kept")
    @ApiResponse(responseCode = "409", description = "Not a DRAFT")
    public ResponseEntity<SalesInvoiceResponse> update(@PathVariable Long id,
                                                       @Valid @RequestBody SalesInvoiceRequest request) {
        return ResponseEntity.ok(invoiceService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a draft sales invoice", description = "ADMIN only; only drafts that never received a number")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @ApiResponse(responseCode = "409", description = "Not a DRAFT, or the invoice already has a number")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        invoiceService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/post")
    @Operation(summary = "Post: assign the number and open the customer's debt",
            description = """
                    DRAFT → POSTED. The first posting assigns the next number of the organization and issue year
                    (SI-2026-00001, no gaps). Opens the debt with the invoice's due date and consumes the customer's
                    unused advances under the same contract, oldest first. Goods lines are issued FIFO from the
                    warehouse: lots received on or before the invoice date, oldest first; the draft's reservation is
                    used up.""")
    @ApiResponse(responseCode = "400", description = "The invoice total is not positive")
    @ApiResponse(responseCode = "409", description = "Not a DRAFT")
    @ApiResponse(responseCode = "422", description = "Not enough free stock, or the accounting policy does not allow the goods to be valued")
    public ResponseEntity<SalesInvoiceResponse> post(@PathVariable Long id) {
        return ResponseEntity.ok(invoiceService.post(id));
    }

    @PostMapping("/{id}/unpost")
    @Operation(summary = "Unpost: reverse the customer's debt",
            description = "POSTED → DRAFT; the number is kept and the goods return to their lots. Refused while customer receipts are allocated to the invoice.")
    @ApiResponse(responseCode = "409", description = "Not POSTED, or receipts are allocated to the invoice")
    public ResponseEntity<SalesInvoiceResponse> unpost(@PathVariable Long id) {
        return ResponseEntity.ok(invoiceService.unpost(id));
    }

    @PostMapping("/{id}/reserve")
    @Operation(summary = "Reserve the goods lines of a draft",
            description = "Holds each goods item in the invoice's warehouse until posting, not tied to a lot. Reserving again replaces the previous reservation; editing or deleting the draft releases it.")
    @ApiResponse(responseCode = "400", description = "The invoice has no goods lines")
    @ApiResponse(responseCode = "409", description = "Not a DRAFT")
    @ApiResponse(responseCode = "422", description = "Not enough free stock (on hand minus other reservations)")
    public ResponseEntity<SalesInvoiceResponse> reserve(@PathVariable Long id) {
        return ResponseEntity.ok(invoiceService.reserve(id));
    }

    @PostMapping("/{id}/release")
    @Operation(summary = "Release the reservation of a draft")
    @ApiResponse(responseCode = "409", description = "Not a DRAFT")
    public ResponseEntity<SalesInvoiceResponse> release(@PathVariable Long id) {
        return ResponseEntity.ok(invoiceService.release(id));
    }
}
