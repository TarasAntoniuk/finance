package com.tarasantoniuk.finance.banking.bankreceipt.enums;

import com.tarasantoniuk.finance.core.contract.enums.ContractType;

/**
 * Types of bank receipt transactions
 */
public enum ReceiptType {
    /**
     * Payment received from a customer; settles the customer's sales invoices, the rest is an advance
     */
    CUSTOMER_PAYMENT,

    /**
     * Loan received from bank or financial institution
     */
    LOAN_RECEIVED,

    /**
     * Investment or capital contribution
     */
    INVESTMENT,

    /**
     * Supplier or contractor returns money; closes unused prepayments in counterparty settlements
     */
    SUPPLIER_REFUND,

    /**
     * Refund from another party (insurer, tax office, bank); not part of settlements
     */
    REFUND,

    /**
     * Interest income from deposits
     */
    INTEREST_INCOME,

    /**
     * Internal transfer from another account
     */
    INTERNAL_TRANSFER,

    /**
     * Other income not covered by above types
     */
    OTHER_INCOME;

    /**
     * The contract type of the counterparty settlements this receipt writes, or null when it writes none:
     * customer payments settle CUSTOMER contracts, supplier refunds close prepayments under SUPPLIER ones.
     */
    public ContractType settlementContractType() {
        return switch (this) {
            case CUSTOMER_PAYMENT -> ContractType.CUSTOMER;
            case SUPPLIER_REFUND -> ContractType.SUPPLIER;
            default -> null;
        };
    }

    public boolean writesSettlements() {
        return settlementContractType() != null;
    }
}
