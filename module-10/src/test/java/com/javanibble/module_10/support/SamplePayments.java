package com.javanibble.module_10.support;

import java.time.Instant;

import org.agrona.MutableDirectBuffer;
import org.agrona.concurrent.UnsafeBuffer;

import com.javanibble.gateway.sbe.Currency;
import com.javanibble.gateway.sbe.MessageHeaderEncoder;
import com.javanibble.gateway.sbe.PaymentRequestedEncoder;
import com.javanibble.gateway.sbe.PaymentSettledEncoder;

/**
 * Sample gateway messages, written with the generated encoders so the tests have real bytes to inspect.
 * <p>
 * The gateway classes under test never see these encoders: they read the same bytes through the IR alone.
 */
public final class SamplePayments {

    public static final long PAYMENT_ID = 7001L;
    public static final long AMOUNT_MINOR = 1999L;
    public static final String MERCHANT = "ACME01";
    public static final String REFERENCE = "INV-2026-001";
    public static final byte[] SIGNATURE = {(byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE};
    public static final long SETTLED_AT = Instant.parse("2026-01-15T09:30:00Z").toEpochMilli();

    private SamplePayments() {
    }

    public static UnsafeBuffer newBuffer() {
        return new UnsafeBuffer(new byte[256]);
    }

    /** A 19.99 EUR payment split 70/30 between two accounts. Returns the encoded length, header included. */
    public static int writeRequested(MutableDirectBuffer buffer, int offset) {
        PaymentRequestedEncoder encoder = new PaymentRequestedEncoder()
                .wrapAndApplyHeader(buffer, offset, new MessageHeaderEncoder())
                .paymentId(PAYMENT_ID);
        encoder.amount().mantissa(AMOUNT_MINOR);
        encoder.currency(Currency.EUR)
                .merchant(MERCHANT);
        encoder.risk().clear().newDevice(true).crossBorder(true);
        encoder.splitsCount(2)
                .next().accountId(5001L).basisPoints(7000)
                .next().accountId(5002L).basisPoints(3000);
        encoder.reference(REFERENCE)
                .putSignature(SIGNATURE, 0, SIGNATURE.length);
        return MessageHeaderEncoder.ENCODED_LENGTH + encoder.encodedLength();
    }

    /** The settlement of {@link #writeRequested}. Returns the encoded length, header included. */
    public static int writeSettled(MutableDirectBuffer buffer, int offset) {
        PaymentSettledEncoder encoder = new PaymentSettledEncoder()
                .wrapAndApplyHeader(buffer, offset, new MessageHeaderEncoder())
                .paymentId(PAYMENT_ID)
                .settledAtEpochMillis(SETTLED_AT);
        return MessageHeaderEncoder.ENCODED_LENGTH + encoder.encodedLength();
    }
}
