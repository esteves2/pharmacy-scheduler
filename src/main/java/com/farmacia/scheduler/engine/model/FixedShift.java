package com.farmacia.scheduler.engine.model;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * A worker's fixed weekday shift (decision 040): the same hours Monday to Friday between
 * {@code from} and {@code to} (null = open-ended), never weekends or public holidays.
 */
public record FixedShift(LocalDate from, LocalDate to, LocalTime start, LocalTime end) {

    /** True on a Monday-Friday inside the period. Holidays are the caller's concern. */
    public boolean appliesOn(LocalDate date) {
        DayOfWeek dow = date.getDayOfWeek();
        if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) return false;
        return coversDate(date);
    }

    /** True if the date is inside the period, whatever the weekday. */
    public boolean coversDate(LocalDate date) {
        return !date.isBefore(from) && (to == null || !date.isAfter(to));
    }
}
