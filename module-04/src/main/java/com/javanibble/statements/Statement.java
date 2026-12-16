package com.javanibble.statements;

import java.util.List;
import java.util.Objects;

/**
 * All bookings on one account in one period: the domain value behind the Module 4 message.
 * <p>
 * Two lists make two repeating groups, one of which has a list inside each element (Module 4.1 and 4.2). The
 * balance rule ties the fixed fields to the group contents, so any mix-up in group order or counts shows up as an
 * {@link UnbalancedStatementException} (Module 4.3).
 *
 * @param accountId           the account
 * @param statementNo         sequence number of the statement for this account
 * @param openingBalanceCents balance before the first entry
 * @param closingBalanceCents balance after the last entry
 * @param entries             the bookings, oldest first; copied
 * @param dailyBalances       end-of-day balances, at most 31; copied
 */
public record Statement(
    long accountId,
    long statementNo,
    long openingBalanceCents,
    long closingBalanceCents,
    List<Entry> entries,
    List<DailyBalance> dailyBalances) {

    public static final int MAX_DAILY_BALANCES = 31;

    public Statement {
        entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
        dailyBalances = List.copyOf(Objects.requireNonNull(dailyBalances, "dailyBalances"));
        if (dailyBalances.size() > MAX_DAILY_BALANCES) {
            throw new IllegalArgumentException("at most 31 daily balances, got " + dailyBalances.size());
        }
        long expected = openingBalanceCents;
        for (Entry entry : entries) {
            expected += entry.signedAmountCents();
        }
        if (expected != closingBalanceCents) {
            throw new UnbalancedStatementException(expected, closingBalanceCents);
        }
    }

    public long totalCreditsCents() {
        return entries.stream().filter(e -> e.direction() == Entry.Direction.CREDIT).mapToLong(Entry::amountCents).sum();
    }

    public long totalDebitsCents() {
        return entries.stream().filter(e -> e.direction() == Entry.Direction.DEBIT).mapToLong(Entry::amountCents).sum();
    }
}
