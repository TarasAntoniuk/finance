package com.tarasantoniuk.finance.purchase.supplier;

import com.tarasantoniuk.finance.common.exception.ResourceNotFoundException;
import com.tarasantoniuk.finance.common.exception.ValidationException;
import com.tarasantoniuk.finance.core.counterparty.entity.Counterparty;
import com.tarasantoniuk.finance.core.counterparty.repository.CounterpartyRepository;
import org.springframework.stereotype.Component;

/**
 * Finds the counterparty a purchase document is bought from: an active supplier or contractor.
 */
@Component
public class SupplierResolver {

    private final CounterpartyRepository counterpartyRepository;

    public SupplierResolver(CounterpartyRepository counterpartyRepository) {
        this.counterpartyRepository = counterpartyRepository;
    }

    public Counterparty requireSupplier(Long supplierId) {
        Counterparty supplier = counterpartyRepository.findById(supplierId)
                .orElseThrow(() -> new ResourceNotFoundException("Counterparty", "id", supplierId));
        if (supplier.getType() == Counterparty.CounterpartyType.CUSTOMER) {
            throw new ValidationException("Counterparty " + supplier.getCode() + " is a customer, not a supplier");
        }
        if (!Boolean.TRUE.equals(supplier.getIsActive())) {
            throw new ValidationException("Counterparty " + supplier.getCode() + " is inactive");
        }
        return supplier;
    }
}
