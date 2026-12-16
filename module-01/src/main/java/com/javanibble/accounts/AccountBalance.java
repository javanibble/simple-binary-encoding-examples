package com.javanibble.accounts;

import java.time.Instant;
import java.util.Objects;

/**
 * The balance of one account at one moment: the domain value that Module 1 sends as an SBE message.
 * <p>
 * Every component is a fixed-size number on the wire, so the message has no strings, groups or variable-length
 * data. That keeps the byte layout simple enough to read by hand (Module 1.4). Money is held in cents as a
 * {@code long}, the usual SBE choice, because the wire format has no decimal type of its own (Module 3.2 shows the
 * composite way).
 *
 * @param accountId           a positive account number
 * @param balanceCents        the booked balance in cents; negative when overdrawn
 * @param overdraftLimitCents how far below zero the balance may go, in cents
 * @param asOf                when the balance was taken, kept to millisecond precision
 */
public record AccountBalance(long accountId, long balanceCents, long overdraftLimitCents, Instant asOf) {

    public AccountBalance {
        if (accountId <= 0) {
            throw new IllegalArgumentException("accountId must be positive: " + accountId);
        }
        if (overdraftLimitCents < 0) {
            throw new IllegalArgumentException("overdraftLimitCents must not be negative: " + overdraftLimitCents);
        }
        Objects.requireNonNull(asOf, "asOf");
        asOf = Instant.ofEpochMilli(asOf.toEpochMilli()); // the wire keeps milliseconds only
    }

    /** What the customer can still spend: the balance plus the overdraft limit. */
    public long availableCents() {
        return balanceCents + overdraftLimitCents;
    }

    public boolean isOverdrawn() {
        return balanceCents < 0;
    }
}
