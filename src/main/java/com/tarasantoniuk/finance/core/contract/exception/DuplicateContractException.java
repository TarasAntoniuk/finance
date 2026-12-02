package com.tarasantoniuk.finance.core.contract.exception;

import com.tarasantoniuk.finance.common.exception.ResourceAlreadyExistsException;

public class DuplicateContractException extends ResourceAlreadyExistsException {

    public DuplicateContractException(String number) {
        super("Contract", "number", number);
    }
}
