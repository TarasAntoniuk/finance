package com.tarasantoniuk.finance.banking.common.validation;

import com.tarasantoniuk.finance.common.exception.ValidationException;
import com.tarasantoniuk.finance.core.contract.entity.Contract;
import com.tarasantoniuk.finance.core.contract.enums.ContractType;

/**
 * A bank document that writes counterparty settlements needs its contract when it is posted. Drafts saved
 * before their type wrote settlements may still lack one.
 */
public final class SettlementContractRule {

    private SettlementContractRule() {
    }

    /**
     * @param expectedType the contract type the document's type settles, or null when it writes no settlements
     */
    public static void requireContract(ContractType expectedType, Contract contract) {
        if (expectedType != null && contract == null) {
            throw new ValidationException("A " + expectedType
                    + " contract is required to post this document; edit the draft and choose one");
        }
    }
}
