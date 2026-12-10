package com.torquebook.domain;

import java.time.LocalDate;
import java.time.Period;

/**
 * How often a task card is meant to be done. Since Step 11 it also decides the due date of
 * the next task: when a task is completed, the next one is due one interval after the day the
 * work was actually done (so doing a job late pushes the next one back too).
 */
public enum Frequency {
    WEEKLY("Weekly", Period.ofWeeks(1)),
    MONTHLY("Monthly", Period.ofMonths(1)),
    QUARTERLY("Quarterly", Period.ofMonths(3)),
    SEMIANNUAL("Every 6 months", Period.ofMonths(6)),
    ANNUAL("Yearly", Period.ofYears(1));

    private final String label;
    private final Period interval;

    Frequency(String label, Period interval) {
        this.label = label;
        this.interval = interval;
    }

    public String getLabel() { return label; }

    /** The date one interval after the given day. java.time handles month ends (Jan 31 + 1 month = Feb 28/29). */
    public LocalDate nextAfter(LocalDate day) {
        return day.plus(interval);
    }
}
