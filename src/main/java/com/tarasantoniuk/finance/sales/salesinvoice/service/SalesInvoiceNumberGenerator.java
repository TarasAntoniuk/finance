package com.tarasantoniuk.finance.sales.salesinvoice.service;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gapless sales invoice numbers per organization and year, such as SI-2026-00001.
 * <p>
 * The counter row is incremented in the posting transaction and stays locked until it ends: concurrent
 * postings of one organization and year wait for each other, and a rolled-back posting returns its number.
 */
@Component
public class SalesInvoiceNumberGenerator {

    static final String PREFIX = "SI";

    private static final String NUMBER_FORMAT = "%s-%d-%05d";

    private static final String NEXT_SEQUENCE_SQL = """
            INSERT INTO sales_invoice_number_series (organization_id, series_year, last_number)
            VALUES (:organizationId, :year, 1)
            ON CONFLICT (organization_id, series_year)
            DO UPDATE SET last_number = sales_invoice_number_series.last_number + 1
            RETURNING last_number
            """;

    private final JdbcClient jdbcClient;

    public SalesInvoiceNumberGenerator(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public String next(Long organizationId, int year) {
        int sequence = jdbcClient.sql(NEXT_SEQUENCE_SQL)
                .param("organizationId", organizationId)
                .param("year", year)
                .query(Integer.class)
                .single();
        return NUMBER_FORMAT.formatted(PREFIX, year, sequence);
    }
}
