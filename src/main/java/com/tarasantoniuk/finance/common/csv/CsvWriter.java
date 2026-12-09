package com.tarasantoniuk.finance.common.csv;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * RFC 4180 CSV in UTF-8 with a byte order mark, so spreadsheet programs read non-Latin text. Text cells
 * that a spreadsheet would run as a formula get a leading apostrophe.
 */
public final class CsvWriter {

    public static final String MEDIA_TYPE = "text/csv";

    private static final String BYTE_ORDER_MARK = "﻿";
    private static final String SEPARATOR = ",";
    private static final String LINE_END = "\r\n";
    private static final String QUOTE = "\"";
    private static final String FORMULA_STARTS = "=+-@\t\r";

    private final StringBuilder text = new StringBuilder(BYTE_ORDER_MARK);

    public CsvWriter row(Object... cells) {
        text.append(Arrays.stream(cells).map(CsvWriter::cell).collect(Collectors.joining(SEPARATOR)))
                .append(LINE_END);
        return this;
    }

    public byte[] toBytes() {
        return text.toString().getBytes(StandardCharsets.UTF_8);
    }

    static String cell(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof BigDecimal number) {
            return number.toPlainString();
        }
        String plain = value.toString();
        return quoteIfNeeded(value instanceof CharSequence ? defuseFormula(plain) : plain);
    }

    private static String defuseFormula(String value) {
        return !value.isEmpty() && FORMULA_STARTS.indexOf(value.charAt(0)) >= 0 ? "'" + value : value;
    }

    private static String quoteIfNeeded(String value) {
        if (!value.contains(SEPARATOR) && !value.contains(QUOTE) && !value.contains("\n") && !value.contains("\r")) {
            return value;
        }
        return QUOTE + value.replace(QUOTE, QUOTE + QUOTE) + QUOTE;
    }
}
