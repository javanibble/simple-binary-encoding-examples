package com.javanibble.statements;

/**
 * The balance at the end of one day of the month: an element of the {@code dailyBalances} group, whose custom
 * dimension type allows at most 31 of them (Module 4.4).
 *
 * @param dayOfMonth   1 to 31
 * @param balanceCents the balance in cents at the end of that day
 */
public record DailyBalance(int dayOfMonth, long balanceCents) {

    public DailyBalance {
        if (dayOfMonth < 1 || dayOfMonth > 31) {
            throw new IllegalArgumentException("dayOfMonth must be 1 to 31: " + dayOfMonth);
        }
    }
}
