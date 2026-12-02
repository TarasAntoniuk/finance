package com.tarasantoniuk.finance.banking.bankreceipt.enums;

/**
 * Types of bank receipt transactions
 */
public enum ReceiptType {
    /**
     * Payment received from customer for goods/services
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
     * Refunds from suppliers and contractors reduce their unused prepayments and are posted to
     * counterparty settlements.
     */
    public boolean settlesSupplierDebt() {
        return this == SUPPLIER_REFUND;
    }
}
