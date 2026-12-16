package com.javanibble.module_08.section_03;

import org.agrona.ExpandableArrayBuffer;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.javanibble.batch.BatchCodec;
import com.javanibble.batch.sbe.MessageHeaderDecoder;
import com.javanibble.batch.sbe.MessageHeaderEncoder;
import com.javanibble.batch.sbe.PaymentBatchDecoder;
import com.javanibble.batch.sbe.PaymentBatchEncoder;
import com.javanibble.module_08.support.SampleBatches;

/**
 * Module 8.3 – every test here FAILS on purpose. Read each failure message.
 * <pre>mvn test -pl module-08 -Dtest=PrecedenceFailuresDemoTest -DexcludedGroups=none</pre>
 * <ul>
 *   <li>Each message names the field, the state the codec is in, and the transitions it would accept.</li>
 *   <li>The state names read like a path through the schema: V0_PAYMENTS_N_CREDITORNAME_DONE.</li>
 * </ul>
 * Paste the codec's CodecStates diagram into a Graphviz viewer to see every legal path at once.
 */
@Tag("expected-failure-tests")
class PrecedenceFailuresDemoTest {

    private final ExpandableArrayBuffer buffer = SampleBatches.newBuffer();

    @Test
    void writeTheReferenceFirst() {
        PaymentBatchEncoder encoder = new PaymentBatchEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder());

        // IllegalStateException: Illegal field access order. Cannot access field "batchReference" in state: V0_BLOCK.
        //   Expected one of these transitions: ["batchId(?)", "debtorAccountId(?)", "createdAtEpochMillis(?)",
        //   "paymentsCount(0)", "paymentsCount(>0)"]. Please see the diagram in the Javadoc of the class
        //   PaymentBatchEncoder#CodecStates.
        encoder.batchReference("SUPPLIERS-2026-01");
    }

    @Test
    void forgetTheRemittance() {
        PaymentBatchEncoder encoder = new PaymentBatchEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder());
        PaymentBatchEncoder.PaymentsEncoder payments = encoder.paymentsCount(2);
        payments.next().paymentId(1L).amountCents(100L).creditorName("Office Space BV");

        // IllegalStateException: Illegal field access order. Cannot access next element in repeating group
        //   "payments" in state: V0_PAYMENTS_N_CREDITORNAME_DONE. Expected one of these transitions:
        //   ["payments.remittanceLength()", "payments.remittance(?)"]. ...
        payments.next();
    }

    @Test
    void stopHalfWay() {
        PaymentBatchEncoder encoder = new PaymentBatchEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder());
        encoder.batchId(77L).paymentsCount(1);

        // IllegalStateException: Not fully encoded, current state: V0_PAYMENTS_N, allowed transitions:
        //   "payments.next()", "payments.resetCountToIndex()"
        encoder.checkEncodingIsComplete();
    }

    @Test
    void readTheGroupTwice() {
        new BatchCodec().encode(SampleBatches.supplierRun(), buffer, 0);
        PaymentBatchDecoder decoder = new PaymentBatchDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());
        decoder.payments().forEach(PaymentBatchDecoder.PaymentsDecoder::sbeSkip);

        // IllegalStateException: Illegal field access order. Cannot decode count of repeating group "payments"
        //   in state: V0_PAYMENTS_1_REMITTANCE_DONE. Expected one of these transitions:
        //   ["payments.resetCountToIndex()", "batchReferenceLength()", "batchReference(?)"]. ...
        decoder.payments();
    }

    @Test
    void useAnEncoderThatWasNeverWrapped() {
        // IllegalStateException: Illegal field access order. Cannot access field "batchId" in state: NOT_WRAPPED.
        //   Expected one of these transitions: ["wrap(version=0)"]. ...
        new PaymentBatchEncoder().batchId(1L);
    }
}
