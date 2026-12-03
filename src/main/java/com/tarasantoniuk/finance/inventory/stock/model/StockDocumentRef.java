package com.tarasantoniuk.finance.inventory.stock.model;

import java.util.Objects;

/**
 * Reference to the document that writes stock, by type name and id. The inventory module does not
 * depend on the modules that own the documents.
 */
public record StockDocumentRef(String type, Long id) {

    public StockDocumentRef {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(id, "id");
    }
}
