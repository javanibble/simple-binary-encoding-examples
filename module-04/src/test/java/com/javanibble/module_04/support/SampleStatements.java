package com.javanibble.module_04.support;

import java.time.Instant;
import java.util.List;

import org.agrona.ExpandableArrayBuffer;

import com.javanibble.statements.DailyBalance;
import com.javanibble.statements.Entry;
import com.javanibble.statements.Statement;

/**
 * Sample statements and buffers for the Module 4 tests.
 */
public final class SampleStatements {

    private static final Instant JAN_2 = Instant.parse("2026-01-02T08:00:00Z");

    private SampleStatements() {
    }

    /** A growing buffer, because a message with groups has no fixed size. */
    public static ExpandableArrayBuffer newBuffer() {
        return new ExpandableArrayBuffer(512);
    }

    /** Salary in, rent and groceries out: three entries (2, 1 and 0 tags) and two daily balances. */
    public static Statement january() {
        return new Statement(1001L, 12L, 50_000L, 300_000L,
            List.of(
                new Entry(1L, Entry.Direction.CREDIT, 400_000L, JAN_2, List.of("SALARY", "INCOME")),
                new Entry(2L, Entry.Direction.DEBIT, 120_000L, JAN_2.plusSeconds(3_600), List.of("RENT")),
                new Entry(3L, Entry.Direction.DEBIT, 30_000L, JAN_2.plusSeconds(7_200), List.of())),
            List.of(new DailyBalance(1, 50_000L), new DailyBalance(2, 300_000L)));
    }

    /** A quiet month: no entries, no daily balances, so both groups are empty. */
    public static Statement quiet() {
        return new Statement(1001L, 13L, 300_000L, 300_000L, List.of(), List.of());
    }
}
