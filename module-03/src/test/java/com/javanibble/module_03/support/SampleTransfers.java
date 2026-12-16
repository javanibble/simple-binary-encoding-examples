package com.javanibble.module_03.support;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;

import org.agrona.concurrent.UnsafeBuffer;

import com.javanibble.transfers.CreditTransfer;
import com.javanibble.transfers.Party;
import com.javanibble.transfers.PaymentScheme;
import com.javanibble.transfers.TransferOption;

/**
 * Sample parties, transfers and buffers for the Module 3 tests.
 */
public final class SampleTransfers {

    /** A Dutch account at ABN AMRO. */
    public static final Party JANE = new Party("NL91ABNA0417164300", "ABNANL2A", "NL");
    /** A German account at Commerzbank. */
    public static final Party MAX = new Party("DE89370400440532013000", "COBADEFFXXX", "DE");

    /** 2026-01-15T09:30:00.123456789Z, with nanoseconds so the timestamp round trip is a real test. */
    public static final Instant CREATED_AT = Instant.parse("2026-01-15T09:30:00.123456789Z");

    private SampleTransfers() {
    }

    /** A 256-byte heap buffer; one CreditTransfer message takes 140 (8 header + 132 block). */
    public static UnsafeBuffer newBuffer() {
        return new UnsafeBuffer(new byte[256]);
    }

    /** €1,250.50 from Jane to Max by SEPA Instant, payee confirmed, no currency conversion. */
    public static CreditTransfer sepaInstant() {
        return new CreditTransfer(
            9_001L, new BigDecimal("1250.50"), "EUR", BigDecimal.ONE, PaymentScheme.SEPA_INSTANT,
            EnumSet.of(TransferOption.INSTANT, TransferOption.PAYEE_CONFIRMED), CREATED_AT,
            LocalDate.of(2026, 1, 15), JANE, MAX);
    }

    /** $980.00 from Max to Jane over SWIFT at a rate of 1.0825, urgent and sanctions-checked. */
    public static CreditTransfer swiftInUsd() {
        return new CreditTransfer(
            9_002L, new BigDecimal("980.00"), "USD", new BigDecimal("1.0825"), PaymentScheme.SWIFT,
            EnumSet.of(TransferOption.URGENT, TransferOption.SANCTIONS_CHECKED), CREATED_AT,
            LocalDate.of(2026, 1, 16), MAX, JANE);
    }
}
