package com.tarasantoniuk.finance.sales.salesinvoice.mapper;

import com.tarasantoniuk.finance.sales.salesinvoice.dto.SalesInvoiceLineResponse;
import com.tarasantoniuk.finance.sales.salesinvoice.dto.SalesInvoiceResponse;
import com.tarasantoniuk.finance.sales.salesinvoice.dto.SalesInvoiceSummary;
import com.tarasantoniuk.finance.sales.salesinvoice.entity.SalesInvoice;
import com.tarasantoniuk.finance.sales.salesinvoice.entity.SalesInvoiceLine;
import org.springframework.stereotype.Component;

@Component
public class SalesInvoiceMapper {

    public SalesInvoiceResponse toResponse(SalesInvoice invoice) {
        return new SalesInvoiceResponse(
                invoice.getId(),
                invoice.getOrganization().getId(),
                invoice.getCustomer().getId(),
                invoice.getCustomer().getName(),
                invoice.getContract().getId(),
                invoice.getContract().getNumber(),
                invoice.getNumber(),
                invoice.getIssueDate(),
                invoice.getDueDate(),
                invoice.getTransactionDateTime(),
                invoice.getCurrency().getCode(),
                invoice.getBuyerReference(),
                invoice.getDescription(),
                invoice.getStatus(),
                invoice.getPostedAt(),
                invoice.getTotalNet(),
                invoice.getTotalVat(),
                invoice.getTotalGross(),
                invoice.vatBreakdown(),
                invoice.getLines().stream().map(this::toLineResponse).toList());
    }

    public SalesInvoiceSummary toSummary(SalesInvoice invoice) {
        return new SalesInvoiceSummary(
                invoice.getId(),
                invoice.getOrganization().getId(),
                invoice.getCustomer().getId(),
                invoice.getCustomer().getName(),
                invoice.getContract().getId(),
                invoice.getContract().getNumber(),
                invoice.getNumber(),
                invoice.getIssueDate(),
                invoice.getDueDate(),
                invoice.getCurrency().getCode(),
                invoice.getStatus(),
                invoice.getTotalGross());
    }

    private SalesInvoiceLineResponse toLineResponse(SalesInvoiceLine line) {
        return new SalesInvoiceLineResponse(
                line.getLineNumber(),
                line.getItem().getId(),
                line.getItem().getCode(),
                line.getItem().getName(),
                line.getDescription(),
                line.getQuantity(),
                line.getUnitCode(),
                line.getUnitPriceNet(),
                line.getLineNet(),
                line.getVatCategory(),
                line.getVatRate());
    }
}
