package com.tarasantoniuk.finance.inventory.report.model;

import com.tarasantoniuk.finance.common.exception.ValidationException;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Whole days from {@code from} to {@code to}, both inclusive.
 */
public record StockPeriod(LocalDate from, LocalDate to) {

    public StockPeriod {
        if (from.isAfter(to)) {
            throw new ValidationException("Period start " + from + " is after its end " + to);
        }
    }

    public static LocalDateTime endOf(LocalDate date) {
        return date.plusDays(1).atStartOfDay();
    }

    public LocalDateTime start() {
        return from.atStartOfDay();
    }

    public LocalDateTime end() {
        return endOf(to);
    }
}
