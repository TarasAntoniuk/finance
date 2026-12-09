package com.tarasantoniuk.finance.common.csv;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class CsvWriterTest {

    @Test
    void toBytes_ShouldStartWithByteOrderMarkAndEndRowsWithCrLf() {
        byte[] bytes = new CsvWriter().row("a", "b").row().toBytes();

        assertThat(new String(bytes, StandardCharsets.UTF_8)).isEqualTo("﻿a,b\r\n\r\n");
    }

    @Test
    void cell_ShouldQuoteSeparatorsQuotesAndLineBreaks() {
        assertThat(CsvWriter.cell("Invoice 7, Acme")).isEqualTo("\"Invoice 7, Acme\"");
        assertThat(CsvWriter.cell("12\" screen")).isEqualTo("\"12\"\" screen\"");
        assertThat(CsvWriter.cell("two\nlines")).isEqualTo("\"two\nlines\"");
    }

    @Test
    void cell_ShouldDefuseTextThatLooksLikeAFormula() {
        assertThat(CsvWriter.cell("=SUM(A1:A9)")).isEqualTo("'=SUM(A1:A9)");
        assertThat(CsvWriter.cell("@cmd")).isEqualTo("'@cmd");
        assertThat(CsvWriter.cell("-1+2")).isEqualTo("'-1+2");
    }

    @Test
    void cell_ShouldWriteNumbersPlainAndKeepTheirSign() {
        assertThat(CsvWriter.cell(new BigDecimal("-2066.67"))).isEqualTo("-2066.67");
        assertThat(CsvWriter.cell(new BigDecimal("1E+3"))).isEqualTo("1000");
    }

    @Test
    void cell_ShouldLeaveNullBlankAndWriteOtherValuesAsText() {
        assertThat(CsvWriter.cell(null)).isEmpty();
        assertThat(CsvWriter.cell(Boolean.TRUE)).isEqualTo("true");
    }
}
