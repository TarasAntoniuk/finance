package com.tarasantoniuk.finance.core.contract.exception;

import com.tarasantoniuk.finance.common.exception.ResourceNotFoundException;

public class ContractNotFoundException extends ResourceNotFoundException {

    public ContractNotFoundException(Long id) {
        super("Contract", "id", id);
    }
}
