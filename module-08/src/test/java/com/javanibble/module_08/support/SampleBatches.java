package com.javanibble.module_08.support;

import java.time.Instant;
import java.util.List;

import org.agrona.ExpandableArrayBuffer;

import com.javanibble.batch.BatchPayment;
import com.javanibble.batch.PaymentBatch;

/**
 * A sample batch and buffers for the Module 8 tests.
 */
public final class SampleBatches {

    private SampleBatches() {
    }

    public static ExpandableArrayBuffer newBuffer() {
        return new ExpandableArrayBuffer(512);
    }

    /** January's supplier run: three payments, €1,780.00 in total. */
    public static PaymentBatch supplierRun() {
        return new PaymentBatch(77L, 1001L, Instant.parse("2026-01-31T17:00:00Z"),
            List.of(
                new BatchPayment(1L, 120_000L, "Office Space BV", "Rent February"),
                new BatchPayment(2L, 45_000L, "Cloud Hosting Ltd", "Invoice 2026-0113"),
                new BatchPayment(3L, 13_000L, "Coffee Supplies", "")),
            "SUPPLIERS-2026-01");
    }
}
