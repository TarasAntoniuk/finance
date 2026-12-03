package com.tarasantoniuk.finance.banking.bankpayment.enums;

import com.tarasantoniuk.finance.core.contract.enums.ContractType;

/**
 * Types of bank payment transactions
 */
public enum PaymentType {
    /**
     * Payment to supplier for goods/services
     */
    SUPPLIER_PAYMENT,

    /**
     * Salary payment to employee
     */
    SALARY,

    /**
     * Tax payment to government
     */
    TAX_PAYMENT,

    /**
     * Loan repayment to bank
     */
    LOAN_REPAYMENT,

    /**
     * Payment to contractor/freelancer
     */
    CONTRACTOR_PAYMENT,

    /**
     * Utility payment (electricity, water, gas, etc.)
     */
    UTILITY_PAYMENT,

    /**
     * Rent payment
     */
    RENT,

    /**
     * Refund to another party; not part of settlements
     */
    REFUND,

    /**
     * Returns a customer's advance; closes the customer's unused advances in counterparty settlements
     */
    CUSTOMER_REFUND,

    /**
     * Transfer between own accounts
     */
    INTERNAL_TRANSFER,

    /**
     * Other payment type
     */
    OTHER;

    /**
     * The contract type of the counterparty settlements this payment writes, or null when it writes none:
     * supplier and contractor payments settle SUPPLIER contracts, customer refunds close advances under
     * CUSTOMER ones.
     */
    public ContractType settlementContractType() {
        return switch (this) {
            case SUPPLIER_PAYMENT, CONTRACTOR_PAYMENT -> ContractType.SUPPLIER;
            case CUSTOMER_REFUND -> ContractType.CUSTOMER;
            default -> null;
        };
    }

    public boolean writesSettlements() {
        return settlementContractType() != null;
    }

    /**
     * Only payments that settle invoices may name the invoices; a refund closes advances.
     */
    public boolean allowsInvoiceAllocations() {
        return this == SUPPLIER_PAYMENT || this == CONTRACTOR_PAYMENT;
    }
}
