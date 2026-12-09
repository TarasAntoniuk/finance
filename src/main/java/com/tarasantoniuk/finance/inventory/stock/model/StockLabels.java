package com.tarasantoniuk.finance.inventory.stock.model;

import java.util.Objects;

/**
 * How reports name a document: free text cut to what lots and movements can store.
 */
public final class StockLabels {

    public static final int MAX_LENGTH = 255;

    private StockLabels() {
    }

    public static String fit(String label) {
        Objects.requireNonNull(label, "label");
        return label.length() <= MAX_LENGTH ? label : label.substring(0, MAX_LENGTH);
    }
}
