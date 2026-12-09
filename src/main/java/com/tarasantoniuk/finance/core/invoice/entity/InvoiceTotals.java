package com.tarasantoniuk.finance.core.invoice.entity;

import com.tarasantoniuk.finance.core.item.enums.VatCategory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Totals of priced lines. VAT is computed once per category and rate (EN 16931 BG-23), not summed from
 * rounded line amounts, so the totals match an electronic invoice.
 */
public record InvoiceTotals(BigDecimal net, BigDecimal vat, BigDecimal gross) {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    public static InvoiceTotals of(Collection<? extends InvoiceLine> lines) {
        List<VatBreakdown> breakdown = vatBreakdown(lines);
        BigDecimal net = breakdown.stream().map(VatBreakdown::taxableAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal vat = breakdown.stream().map(VatBreakdown::vatAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new InvoiceTotals(net, vat, net.add(vat));
    }

    public static List<VatBreakdown> vatBreakdown(Collection<? extends InvoiceLine> lines) {
        Map<VatGroup, BigDecimal> taxableByGroup = new TreeMap<>(VatGroup.ORDER);
        for (InvoiceLine line : lines) {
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

    private record VatGroup(VatCategory category, BigDecimal rate) {
        static final Comparator<VatGroup> ORDER = Comparator
                .comparing(VatGroup::category)
                .thenComparing(VatGroup::rate);
    }
}
