package com.tarasantoniuk.finance.core.invoice.entity;

import com.tarasantoniuk.finance.common.document.entity.BaseDocument;
import com.tarasantoniuk.finance.core.contract.entity.Contract;
import com.tarasantoniuk.finance.core.currency.entity.Currency;
import com.tarasantoniuk.finance.core.item.enums.VatCategory;
import jakarta.persistence.Column;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MappedSuperclass;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Header fields and totals shared by purchase and sales invoices, named after EN 16931 business terms.
 * Totals are always derived from the lines.
 *
 * @param <L> the invoice's own line type
 */
@MappedSuperclass
public abstract class InvoiceDocument<L extends InvoiceLine> extends BaseDocument {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    /** BT-12 Contract reference; settlements are kept per contract. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contract_id", nullable = false)
    private Contract contract;

    /** BT-2 */
    @Column(name = "issue_date", nullable = false)
    private LocalDate issueDate;

    /** BT-9 */
    @Column(name = "due_date")
    private LocalDate dueDate;

    /** BT-5 */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "currency_id", nullable = false)
    private Currency currency;

    /** BT-10 */
    @Column(name = "buyer_reference", length = 100)
    private String buyerReference;

    /** BT-109 */
    @Column(name = "total_net", nullable = false, precision = 19, scale = 2)
    private BigDecimal totalNet = BigDecimal.ZERO;

    /** BT-110 */
    @Column(name = "total_vat", nullable = false, precision = 19, scale = 2)
    private BigDecimal totalVat = BigDecimal.ZERO;

    /** BT-112 */
    @Column(name = "total_gross", nullable = false, precision = 19, scale = 2)
    private BigDecimal totalGross = BigDecimal.ZERO;

    /**
     * The persistent line collection of the concrete invoice.
     */
    protected abstract List<L> lines();

    /**
     * Links a line to this invoice before it is added.
     */
    protected abstract void attach(L line);

    /**
     * Replaces all lines, numbers them from 1 and recalculates the totals.
     */
    public void replaceLines(List<L> newLines) {
        List<L> lines = lines();
        lines.clear();
        int lineNumber = 1;
        for (L line : newLines) {
            attach(line);
            line.setLineNumber(lineNumber++);
            line.recalculateNet();
            lines.add(line);
        }
        recalculateTotals();
    }

    /**
     * Lines of GOODS items: they move stock, the other lines do not.
     */
    public List<L> goodsLines() {
        return lines().stream().filter(InvoiceLine::isGoods).toList();
    }

    public List<L> getLines() {
        return Collections.unmodifiableList(lines());
    }

    /**
     * VAT is computed once per category and rate (EN 16931 BG-23), not summed from rounded line
     * amounts, so the totals match an electronic invoice.
     */
    public List<VatBreakdown> vatBreakdown() {
        Map<VatGroup, BigDecimal> taxableByGroup = new TreeMap<>(VatGroup.ORDER);
        for (L line : lines()) {
            taxableByGroup.merge(new VatGroup(line.getVatCategory(), line.getVatRate().stripTrailingZeros()),
                    line.getLineNet(), BigDecimal::add);
        }
        return taxableByGroup.entrySet().stream()
                .map(entry -> new VatBreakdown(
                        entry.getKey().category(),
                        entry.getKey().rate().setScale(InvoiceLine.AMOUNT_SCALE, RoundingMode.UNNECESSARY),
                        entry.getValue(),
                        entry.getValue().multiply(entry.getKey().rate())
                                .divide(HUNDRED, InvoiceLine.AMOUNT_SCALE, RoundingMode.HALF_UP)))
                .toList();
    }

    private void recalculateTotals() {
        List<VatBreakdown> breakdown = vatBreakdown();
        totalNet = breakdown.stream().map(VatBreakdown::taxableAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        totalVat = breakdown.stream().map(VatBreakdown::vatAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        totalGross = totalNet.add(totalVat);
    }

    private record VatGroup(VatCategory category, BigDecimal rate) {
        static final Comparator<VatGroup> ORDER = Comparator
                .comparing(VatGroup::category)
                .thenComparing(VatGroup::rate);
    }

    public Contract getContract() {
        return contract;
    }

    public void setContract(Contract contract) {
        this.contract = contract;
    }

    public LocalDate getIssueDate() {
        return issueDate;
    }

    public void setIssueDate(LocalDate issueDate) {
        this.issueDate = issueDate;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDate dueDate) {
        this.dueDate = dueDate;
    }

    public Currency getCurrency() {
        return currency;
    }

    public void setCurrency(Currency currency) {
        this.currency = currency;
    }

    public String getBuyerReference() {
        return buyerReference;
    }

    public void setBuyerReference(String buyerReference) {
        this.buyerReference = buyerReference;
    }

    public BigDecimal getTotalNet() {
        return totalNet;
    }

    public BigDecimal getTotalVat() {
        return totalVat;
    }

    public BigDecimal getTotalGross() {
        return totalGross;
    }
}
