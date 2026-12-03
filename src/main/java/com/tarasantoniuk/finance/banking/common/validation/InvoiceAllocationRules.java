package com.tarasantoniuk.finance.banking.common.validation;

import com.tarasantoniuk.finance.common.exception.ValidationException;

import java.math.BigDecimal;
import java.util.List;
import java.util.function.Function;

/**
 * Rules shared by explicit invoice allocations of bank payments and receipts: each invoice at most once,
 * and together no more than the document's amount. Whether each invoice is still open is checked by
 * settlements when the document is posted.
 */
public final class InvoiceAllocationRules {

    private InvoiceAllocationRules() {
    }

    public static <A> void validate(List<A> allocations, Function<A, Long> invoiceId, Function<A, BigDecimal> amount,
                                    BigDecimal documentAmount, String invoiceName, String documentName) {
        long distinctInvoices = allocations.stream().map(invoiceId).distinct().count();
        if (distinctInvoices != allocations.size()) {
            throw new ValidationException("Each " + invoiceName + " may be allocated only once per " + documentName);
        }
        BigDecimal allocated = allocations.stream().map(amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (allocated.compareTo(documentAmount) > 0) {
            throw new ValidationException("Allocations " + allocated + " exceed the " + documentName + " amount " + documentAmount);
        }
    }
}
