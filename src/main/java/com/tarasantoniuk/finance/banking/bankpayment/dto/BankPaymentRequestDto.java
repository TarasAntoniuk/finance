package com.tarasantoniuk.finance.banking.bankpayment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * DTO for creating and updating bank payments
 */
@Schema(description = "Request data for creating or updating a bank payment")
public class BankPaymentRequestDto extends BaseBankPaymentDto {

    @Schema(
            description = "ID of the bank account from which the payment is made",
            example = "1",
            required = true
    )
    @NotNull(message = "Account ID is required")
    private Long accountId;

    @Schema(
            description = "ID of the counterparty (payee)",
            example = "7",
            required = true
    )
    @NotNull(message = "Counterparty ID is required")
    private Long counterpartyId;

    @Schema(
            description = "ID of the counterparty's bank account (optional)",
            example = "6"
    )
    private Long counterpartyBankAccountId;

    @Schema(
            description = "Contract with the counterparty; required for SUPPLIER_PAYMENT and CONTRACTOR_PAYMENT (an active SUPPLIER contract), must be empty for the other types",
            example = "3"
    )
    private Long contractId;

    @Schema(
            description = "ID of the currency for the transaction",
            example = "2",
            required = true
    )
    @NotNull(message = "Currency ID is required")
    private Long currencyId;

    @Schema(
            description = "ID of the organization making the payment",
            example = "1",
            required = true
    )
    @NotNull(message = "Organization ID is required")
    private Long organizationId;

    // Getters and Setters

    public Long getAccountId() {
        return accountId;
    }

    public void setAccountId(Long accountId) {
        this.accountId = accountId;
    }

    public Long getCounterpartyId() {
        return counterpartyId;
    }

    public void setCounterpartyId(Long counterpartyId) {
        this.counterpartyId = counterpartyId;
    }

    public Long getContractId() {
        return contractId;
    }

    public void setContractId(Long contractId) {
        this.contractId = contractId;
    }

    public Long getCounterpartyBankAccountId() {
        return counterpartyBankAccountId;
    }

    public void setCounterpartyBankAccountId(Long counterpartyBankAccountId) {
        this.counterpartyBankAccountId = counterpartyBankAccountId;
    }

    public Long getCurrencyId() {
        return currencyId;
    }

    public void setCurrencyId(Long currencyId) {
        this.currencyId = currencyId;
    }

    public Long getOrganizationId() {
        return organizationId;
    }

    public void setOrganizationId(Long organizationId) {
        this.organizationId = organizationId;
    }
}