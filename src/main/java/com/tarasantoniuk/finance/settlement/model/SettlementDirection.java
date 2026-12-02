package com.tarasantoniuk.finance.settlement.model;

import com.tarasantoniuk.finance.core.contract.enums.ContractType;

import java.math.BigDecimal;

/**
 * Who owes whom under a contract. Settlement amounts are stored from the organization's side:
 * positive = the organization owes, negative = the counterparty owes. Allocation works in debt terms
 * (an invoice is a positive debt, an advance a negative one) and converts at the edge, so one algorithm
 * serves suppliers and customers.
 */
public enum SettlementDirection {

    /** Supplier contracts: invoices are what the organization owes. */
    PAYABLE(BigDecimal.ONE),

    /** Customer contracts: invoices are what the customer owes the organization. */
    RECEIVABLE(BigDecimal.ONE.negate());

    private final BigDecimal sign;

    SettlementDirection(BigDecimal sign) {
        this.sign = sign;
    }

    public static SettlementDirection of(ContractType contractType) {
        return contractType == ContractType.CUSTOMER ? RECEIVABLE : PAYABLE;
    }

    /** Debt amount → stored amount. */
    public BigDecimal stored(BigDecimal debt) {
        return debt.multiply(sign);
    }

    /** Stored amount → debt amount. */
    public BigDecimal debt(BigDecimal stored) {
        return stored.multiply(sign);
    }

    public BigDecimal sign() {
        return sign;
    }
}
