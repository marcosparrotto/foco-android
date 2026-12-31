package br.foco.usage;

import java.time.DayOfWeek;
import java.time.LocalDate;

record DailyLimit(int weekdayMinutes, int weekendMinutes) {
    static final int MAX_MINUTES = 24 * 60;

    DailyLimit {
        if (weekdayMinutes < 0 || weekdayMinutes > MAX_MINUTES
                || weekendMinutes < 0 || weekendMinutes > MAX_MINUTES) {
            throw new IllegalArgumentException("Daily limits must be between 0 and 1440 minutes.");
        }
    }

    long allowance(LocalDate date) {
        boolean weekend = date.getDayOfWeek() == DayOfWeek.SATURDAY
                || date.getDayOfWeek() == DayOfWeek.SUNDAY;
        return (weekend ? weekendMinutes : weekdayMinutes) * 60_000L;
    }

    long remaining(LocalDate date, long used) {
        return Math.max(0, allowance(date) - used);
    }
}
