package com.javanibble.module_11.support;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

import org.agrona.DirectBuffer;

import com.javanibble.ledger.Posting;
import com.javanibble.ledger.Side;

/**
 * Sample postings and a hex helper for the Module 11 tests.
 */
public final class SamplePostings {

    public static final long ACCOUNT = 4001L;
    public static final long POSTED_AT_NANOS = Instant.parse("2026-01-31T17:00:00Z").toEpochMilli() * 1_000_000L;

    private SamplePostings() {
    }

    /** Posting 1: a 2,500.00 salary credited to {@link #ACCOUNT}. */
    public static Posting salary() {
        return new Posting(1L, ACCOUNT, 250_000L, Side.CREDIT, POSTED_AT_NANOS);
    }

    /** Posting 2: 1,200.00 rent debited from {@link #ACCOUNT}. */
    public static Posting rent() {
        return new Posting(2L, ACCOUNT, 120_000L, Side.DEBIT, POSTED_AT_NANOS + 1_000L);
    }

    /**
     * {@code count} postings spread over {@code accounts} accounts (ids 1 to accounts). Every third posting is a
     * debit; each amount is 100 cents times the posting id.
     */
    public static List<Posting> many(int count, int accounts) {
        List<Posting> postings = new ArrayList<>(count);
        for (int id = 1; id <= count; id++) {
            Side side = id % 3 == 0 ? Side.DEBIT : Side.CREDIT;
            postings.add(new Posting(id, 1 + (id % accounts), 100L * id, side, POSTED_AT_NANOS + id));
        }
        return postings;
    }

    /** The bytes in [offset, offset + length) as space-separated hex. */
    public static String hex(DirectBuffer buffer, int offset, int length) {
        byte[] bytes = new byte[length];
        buffer.getBytes(offset, bytes);
        return HexFormat.ofDelimiter(" ").formatHex(bytes);
    }
}
