package com.javanibble.batch;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.agrona.DirectBuffer;
import org.agrona.MutableDirectBuffer;

import com.javanibble.batch.sbe.MessageHeaderDecoder;
import com.javanibble.batch.sbe.MessageHeaderEncoder;
import com.javanibble.batch.sbe.PaymentBatchDecoder;
import com.javanibble.batch.sbe.PaymentBatchEncoder;

/**
 * Converts {@link PaymentBatch} values to and from SBE messages whose codecs check access order.
 * <p>
 * Design choices that make it a good subject for the lessons:
 * <ul>
 *   <li>It writes and reads in exactly schema order, so the generated state machine never objects (Module 8.1).</li>
 *   <li>It calls {@code checkEncodingIsComplete()} after the last field, which throws if anything the schema
 *       requires was left out – for example a group element that was counted but never written (Module 8.1).</li>
 *   <li>{@link #totalCents} reads only the amounts, and must skip every var data field explicitly to be allowed to
 *       move on (Module 8.2).</li>
 * </ul>
 */
public final class BatchCodec {

    private final MessageHeaderEncoder headerEncoder = new MessageHeaderEncoder();
    private final PaymentBatchEncoder encoder = new PaymentBatchEncoder();
    private final MessageHeaderDecoder headerDecoder = new MessageHeaderDecoder();
    private final PaymentBatchDecoder decoder = new PaymentBatchDecoder();

    /** Writes the batch at {@code offset}; returns the number of bytes written. */
    public int encode(PaymentBatch batch, MutableDirectBuffer buffer, int offset) {
        Objects.requireNonNull(batch, "batch");
        Objects.requireNonNull(buffer, "buffer");

        encoder.wrapAndApplyHeader(buffer, offset, headerEncoder)
            .batchId(batch.batchId())
            .debtorAccountId(batch.debtorAccountId())
            .createdAtEpochMillis(batch.createdAt().toEpochMilli());

        PaymentBatchEncoder.PaymentsEncoder payments = encoder.paymentsCount(batch.payments().size());
        for (BatchPayment payment : batch.payments()) {
            payments.next()
                .paymentId(payment.paymentId())
                .amountCents(payment.amountCents())
                .creditorName(payment.creditorName())
                .remittance(payment.remittance());
        }
        encoder.batchReference(batch.reference());
        encoder.checkEncodingIsComplete();

        return MessageHeaderEncoder.ENCODED_LENGTH + encoder.encodedLength();
    }

    /** Reads the batch at {@code offset}. */
    public PaymentBatch decode(DirectBuffer buffer, int offset) {
        Objects.requireNonNull(buffer, "buffer");
        decoder.wrapAndApplyHeader(buffer, offset, headerDecoder);

        long batchId = decoder.batchId();
        long debtor = decoder.debtorAccountId();
        Instant createdAt = Instant.ofEpochMilli(decoder.createdAtEpochMillis());
        List<BatchPayment> payments = new ArrayList<>();
        for (PaymentBatchDecoder.PaymentsDecoder payment : decoder.payments()) {
            payments.add(new BatchPayment(
                payment.paymentId(), payment.amountCents(), payment.creditorName(), payment.remittance()));
        }
        String reference = decoder.batchReference();

        return new PaymentBatch(batchId, debtor, createdAt, payments, reference);
    }

    /** Adds up the amounts without decoding names or texts; the var data is skipped, not read. */
    public long totalCents(DirectBuffer buffer, int offset) {
        Objects.requireNonNull(buffer, "buffer");
        decoder.wrapAndApplyHeader(buffer, offset, headerDecoder);

        long total = 0;
        for (PaymentBatchDecoder.PaymentsDecoder payment : decoder.payments()) {
            total += payment.amountCents();
            payment.skipCreditorName(); // with precedence checks, next() is refused until both are passed
            payment.skipRemittance();
        }
        return total;
    }
}
