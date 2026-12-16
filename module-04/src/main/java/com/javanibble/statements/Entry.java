package com.javanibble.statements;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * One booking on a statement. It is an element of the {@code entries} group, and its tags form a group nested
 * inside it (Module 4.2).
 *
 * @param entryId  unique id of the booking
 * @param direction whether money came in or went out
 * @param amountCents the amount in cents, always positive; the direction gives the sign
 * @param bookedAt  when the booking was made, to the millisecond
 * @param tags      short category codes such as {@code SALARY} or {@code GROCERY}; copied, may be empty
 */
public record Entry(long entryId, Direction direction, long amountCents, Instant bookedAt, List<String> tags) {

    private static final Pattern TAG = Pattern.compile("[A-Z]{1,8}");

    public Entry {
        Objects.requireNonNull(direction, "direction");
        Objects.requireNonNull(bookedAt, "bookedAt");
        tags = List.copyOf(Objects.requireNonNull(tags, "tags"));
        if (amountCents <= 0) {
            throw new IllegalArgumentException("amountCents must be positive: " + amountCents);
        }
        for (String tag : tags) {
            if (!TAG.matcher(tag).matches()) {
                throw new IllegalArgumentException("tag must be 1 to 8 upper-case letters: " + tag);
            }
        }
        bookedAt = Instant.ofEpochMilli(bookedAt.toEpochMilli());
    }

    /** The amount with the sign the balance sees: positive for a credit, negative for a debit. */
    public long signedAmountCents() {
        return direction == Direction.CREDIT ? amountCents : -amountCents;
    }

    public enum Direction {
        CREDIT,
        DEBIT
    }
}
