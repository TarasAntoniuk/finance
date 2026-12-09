package com.tarasantoniuk.finance.sales.salesinvoice.mapper;

import com.tarasantoniuk.finance.sales.salesinvoice.dto.SalesInvoiceLineResponse;
import com.tarasantoniuk.finance.sales.salesinvoice.dto.SalesInvoiceResponse;
import com.tarasantoniuk.finance.sales.salesinvoice.dto.SalesInvoiceSummary;
import com.tarasantoniuk.finance.sales.salesinvoice.entity.SalesInvoice;
import com.tarasantoniuk.finance.sales.salesinvoice.entity.SalesInvoiceLine;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Objects;

@Component
public class SalesInvoiceMapper {

    public SalesInvoiceResponse toResponse(SalesInvoice invoice, boolean reserved) {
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
                invoice.getWarehouse() != null ? invoice.getWarehouse().getId() : null,
                invoice.getWarehouse() != null ? invoice.getWarehouse().getName() : null,
                invoice.getBuyerReference(),
                invoice.getDescription(),
                invoice.getStatus(),
                invoice.getPostedAt(),
                invoice.getTotalNet(),
                invoice.getTotalVat(),
                invoice.getTotalGross(),
                costOfGoods(invoice),
                reserved,
                invoice.vatBreakdown(),
                invoice.getLines().stream().map(this::toLineResponse).toList());
    }

    public SalesInvoiceSummary toSummary(SalesInvoice invoice, boolean reserved) {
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
                invoice.getTotalGross(),
                invoice.getWarehouse() != null ? invoice.getWarehouse().getId() : null,
                reserved);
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
                line.getVatRate(),
                line.getCostOfGoods());
    }

    private static BigDecimal costOfGoods(SalesInvoice invoice) {
        return invoice.getLines().stream()
                .map(SalesInvoiceLine::getCostOfGoods)
                .filter(Objects::nonNull)
                .reduce(BigDecimal::add)
                .orElse(null);
    }
}
