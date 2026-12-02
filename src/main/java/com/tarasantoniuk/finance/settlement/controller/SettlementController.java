package com.tarasantoniuk.finance.settlement.controller;

import com.tarasantoniuk.finance.settlement.dto.CounterpartyBalance;
import com.tarasantoniuk.finance.settlement.dto.CounterpartyPayable;
import com.tarasantoniuk.finance.settlement.dto.CounterpartyReceivable;
import com.tarasantoniuk.finance.settlement.dto.OpenItemResponse;
import com.tarasantoniuk.finance.settlement.service.SettlementQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/settlements")
@Tag(name = "Settlements", description = "What is owed between the organization and its counterparties: balances by contract and open documents")
public class SettlementController {

    private final SettlementQueryService settlementQueryService;

    public SettlementController(SettlementQueryService settlementQueryService) {
        this.settlementQueryService = settlementQueryService;
    }

    @GetMapping("/payables")
    @Operation(summary = "What the organization owes suppliers, per counterparty and currency",
            description = "SUPPLIER contracts only. Positive balance: we owe; negative: prepaid. Overdue counts unpaid invoices past their due date.")
    public ResponseEntity<List<CounterpartyPayable>> getPayables(
            @Parameter(description = "ADMIN only: limit to one organization")
            @RequestParam(required = false) Long organizationId) {
        return ResponseEntity.ok(settlementQueryService.getPayables(organizationId));
    }

    @GetMapping("/receivables")
    @Operation(summary = "What customers owe the organization, per counterparty and currency",
            description = "CUSTOMER contracts only. Positive balance: the customer owes; negative: paid in advance. Overdue counts unpaid sales invoices past their due date.")
    public ResponseEntity<List<CounterpartyReceivable>> getReceivables(
            @Parameter(description = "ADMIN only: limit to one organization")
            @RequestParam(required = false) Long organizationId) {
        return ResponseEntity.ok(settlementQueryService.getReceivables(organizationId));
    }

    @GetMapping("/balances")
    @Operation(summary = "Balances by counterparty, contract and settlement document",
            description = "One entry per counterparty and currency with the net balance, broken down by contract and then by open invoice or prepayment. Positive: we owe; negative: the counterparty owes us.")
    public ResponseEntity<List<CounterpartyBalance>> getBalances(
            @Parameter(description = "Limit to one counterparty")
            @RequestParam(required = false) Long counterpartyId,
            @Parameter(description = "ADMIN only: limit to one organization")
            @RequestParam(required = false) Long organizationId) {
        return ResponseEntity.ok(settlementQueryService.getBalances(counterpartyId, organizationId));
    }

    @GetMapping("/counterparties/{counterpartyId}/open-items")
    @Operation(summary = "Open invoices and prepayments of a counterparty", description = "Oldest due date first")
    public ResponseEntity<List<OpenItemResponse>> getOpenItems(
            @PathVariable Long counterpartyId,
            @Parameter(description = "ADMIN only: limit to one organization")
            @RequestParam(required = false) Long organizationId) {
        return ResponseEntity.ok(settlementQueryService.getOpenItems(counterpartyId, organizationId));
    }
}
