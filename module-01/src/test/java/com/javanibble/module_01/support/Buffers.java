package com.javanibble.module_01.support;

import java.time.Instant;
import java.util.HexFormat;

import org.agrona.DirectBuffer;
import org.agrona.concurrent.UnsafeBuffer;

import com.javanibble.accounts.AccountBalance;

/**
 * Buffers and sample values shared by the Module 1 tests.
 */
public final class Buffers {

    /** 2026-01-15T09:30:00Z, a fixed instant so encoded bytes are the same on every run. */
    public static final Instant AS_OF = Instant.parse("2026-01-15T09:30:00Z");

    private Buffers() {
    }

    /** A fresh 128-byte heap buffer, far bigger than one AccountBalance message (40 bytes). */
    public static UnsafeBuffer newBuffer() {
        return new UnsafeBuffer(new byte[128]);
    }

    /** Account 1001 with €250.00 booked and a €100.00 overdraft limit. */
    public static AccountBalance sampleBalance() {
        return new AccountBalance(1001L, 25_000L, 10_000L, AS_OF);
    }

    /** The bytes {@code [offset, offset + length)} as lower-case hex pairs separated by spaces, e.g. {@code "28 00 01 00"}. */
    public static String hex(DirectBuffer buffer, int offset, int length) {
        byte[] bytes = new byte[length];
        buffer.getBytes(offset, bytes);
        return HexFormat.ofDelimiter(" ").formatHex(bytes);
    }
}
