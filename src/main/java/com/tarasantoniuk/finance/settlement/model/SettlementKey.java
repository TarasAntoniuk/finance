package com.tarasantoniuk.finance.settlement.model;

import java.util.Objects;

/**
 * Balance key of counterparty settlements: allocation, prepayment offsets and refunds stay within
 * one organization, counterparty, contract and currency.
 */
public record SettlementKey(Long organizationId, Long counterpartyId, Long contractId, Long currencyId) {

    public SettlementKey {
        Objects.requireNonNull(organizationId, "organizationId");
        Objects.requireNonNull(counterpartyId, "counterpartyId");
        Objects.requireNonNull(contractId, "contractId");
        Objects.requireNonNull(currencyId, "currencyId");
    }
}
