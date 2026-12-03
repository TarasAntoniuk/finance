package com.tarasantoniuk.finance.inventory.stock.service;

import com.tarasantoniuk.finance.core.accountingpolicy.entity.AccountingPolicy;
import com.tarasantoniuk.finance.core.accountingpolicy.repository.AccountingPolicyRepository;
import com.tarasantoniuk.finance.inventory.stock.exception.InventoryValuationException;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Reads how goods are valued from the organization's accounting policy for the year: costs are kept in
 * the policy currency only, until conversion of foreign-currency costs exists.
 */
@Component
public class InventoryValuationPolicy {

    private final AccountingPolicyRepository accountingPolicyRepository;

    public InventoryValuationPolicy(AccountingPolicyRepository accountingPolicyRepository) {
        this.accountingPolicyRepository = accountingPolicyRepository;
    }

    public void requireCostCurrency(Long organizationId, LocalDate date, Long currencyId) {
        AccountingPolicy policy = findPolicy(organizationId, date);
        if (!policy.getCurrency().getId().equals(currencyId)) {
            throw new InventoryValuationException("Goods are valued in " + policy.getCurrency().getCode()
                    + ", the accounting currency for " + date.getYear()
                    + "; costs in other currencies are not supported yet");
        }
    }

    private AccountingPolicy findPolicy(Long organizationId, LocalDate date) {
        return accountingPolicyRepository.findByOrganizationIdAndYearWithRelations(organizationId, date.getYear())
                .orElseThrow(() -> new InventoryValuationException("Organization " + organizationId
                        + " has no accounting policy for " + date.getYear() + "; create one to keep goods"));
    }
}
