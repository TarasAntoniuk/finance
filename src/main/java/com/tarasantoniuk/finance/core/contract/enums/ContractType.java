package com.tarasantoniuk.finance.core.contract.enums;

/**
 * Side of the relationship a contract governs. It decides which documents may reference the
 * contract: purchases and supplier payments need a SUPPLIER contract, sales and customer receipts a
 * CUSTOMER one.
 */
public enum ContractType {
    SUPPLIER,
    CUSTOMER
}
