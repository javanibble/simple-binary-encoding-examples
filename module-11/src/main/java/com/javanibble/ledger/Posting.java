package com.javanibble.ledger;

import java.util.Objects;

/**
 * One ledger posting: an amount moved into or out of one account at one moment.
 * <p>
 * Every field is a fixed-size number, so each encoded posting is exactly the same length. That makes postings
 * easy to send over a channel (Module 11.2) and to store one after another in a memory-mapped file (Module 11.3).
 *
 * @param postingId     a positive, unique id
 * @param accountId     the account the money moves for
 * @param amountCents   a positive amount; {@code side} gives the direction
 * @param side          debit or credit
 * @param postedAtNanos when it was posted, in nanoseconds since the epoch
 */
public record Posting(long postingId, long accountId, long amountCents, Side side, long postedAtNanos) {

    public Posting {
        if (postingId <= 0) {
            throw new IllegalArgumentException("postingId must be positive: " + postingId);
        }
        if (amountCents <= 0) {
            throw new IllegalArgumentException("amountCents must be positive: " + amountCents);
        }
        Objects.requireNonNull(side, "side");
    }

    /** The amount as it changes the balance. */
    public long signedAmount() {
        return side.signed(amountCents);
    }
}
