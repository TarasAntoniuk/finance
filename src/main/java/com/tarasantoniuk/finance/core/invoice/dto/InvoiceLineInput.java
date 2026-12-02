package com.tarasantoniuk.finance.core.invoice.dto;

import com.tarasantoniuk.finance.core.item.enums.VatCategory;

import java.math.BigDecimal;

/**
 * What a client enters for one invoice line. Unit code and VAT default to the item's values when omitted.
 */
public interface InvoiceLineInput {

    Long itemId();

    String description();

    BigDecimal quantity();

    String unitCode();

    BigDecimal unitPriceNet();

    VatCategory vatCategory();

    BigDecimal vatRate();
}
