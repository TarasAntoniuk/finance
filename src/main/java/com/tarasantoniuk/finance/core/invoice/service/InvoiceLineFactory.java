package com.tarasantoniuk.finance.core.invoice.service;

import com.tarasantoniuk.finance.common.exception.ValidationException;
import com.tarasantoniuk.finance.core.invoice.dto.InvoiceLineInput;
import com.tarasantoniuk.finance.core.invoice.entity.InvoiceLine;
import com.tarasantoniuk.finance.core.item.entity.Item;
import com.tarasantoniuk.finance.core.item.exception.ItemNotFoundException;
import com.tarasantoniuk.finance.core.item.repository.ItemRepository;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Builds invoice lines from client input: the item must exist and be active, unit code and VAT default
 * to the item's values, goods keep the item's unit, and the VAT category must allow the rate.
 */
@Component
public class InvoiceLineFactory {

    private final ItemRepository itemRepository;

    public InvoiceLineFactory(ItemRepository itemRepository) {
        this.itemRepository = itemRepository;
    }

    public <L extends InvoiceLine> List<L> build(List<? extends InvoiceLineInput> inputs, Supplier<L> newLine) {
        List<L> lines = new ArrayList<>(inputs.size());
        for (int index = 0; index < inputs.size(); index++) {
            lines.add(build(inputs.get(index), index + 1, newLine.get()));
        }
        return lines;
    }

    private <L extends InvoiceLine> L build(InvoiceLineInput input, int lineNumber, L line) {
        Item item = itemRepository.findById(input.itemId())
                .orElseThrow(() -> new ItemNotFoundException(input.itemId()));
        if (!Boolean.TRUE.equals(item.getIsActive())) {
            throw new ValidationException("Line " + lineNumber + ": item " + item.getCode() + " is inactive");
        }
        if ((input.vatCategory() == null) != (input.vatRate() == null)) {
            throw new ValidationException("Line " + lineNumber + ": give VAT category and rate together, or neither");
        }

        line.setItem(item);
        line.setDescription(input.description());
        line.setQuantity(input.quantity());
        line.setUnitPriceNet(input.unitPriceNet());
        line.setUnitCode(input.unitCode() != null ? input.unitCode() : item.getUnitCode());
        if (line.isGoods() && !line.getUnitCode().equals(item.getUnitCode())) {
            throw new ValidationException("Line " + lineNumber + ": goods are counted in " + item.getUnitCode()
                    + ", the unit of item " + item.getCode() + "; unit conversion is not supported");
        }
        line.setVatCategory(input.vatCategory() != null ? input.vatCategory() : item.getVatCategory());
        line.setVatRate(input.vatRate() != null ? input.vatRate() : item.getVatRate());
        if (!line.getVatCategory().isConsistentWith(line.getVatRate())) {
            throw new ValidationException("Line " + lineNumber + ": VAT category " + line.getVatCategory()
                    + " does not allow rate " + line.getVatRate());
        }
        return line;
    }
}
