package com.javanibble.module_08.section_01;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.agrona.ExpandableArrayBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.batch.BatchCodec;
import com.javanibble.batch.sbe.MessageHeaderEncoder;
import com.javanibble.batch.sbe.PaymentBatchEncoder;
import com.javanibble.module_08.support.SampleBatches;

/**
 * Module 8.1 lab – the encoder refuses to write out of order.
 * <ul>
 *   <li>{@code sbe.generate.precedence.checks=true} adds a state machine to every codec (see its Javadoc).</li>
 *   <li>Fixed fields may be written in any order and more than once; groups and var data only in schema order.</li>
 *   <li>The exception names the field, the current state and the calls that would be allowed.</li>
 *   <li>{@code checkEncodingIsComplete()} catches what was left out, such as a counted but missing element.</li>
 * </ul>
 * Turn the checks on in development and tests; Module 1–7 bugs that went silent now throw at the bad call.
 */
class EncodingOrderChecksTest {

    private final ExpandableArrayBuffer buffer = SampleBatches.newBuffer();
    private final PaymentBatchEncoder encoder =
        new PaymentBatchEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder());

    @Test
    void fixedFieldsInAnyOrder() {
        encoder.createdAtEpochMillis(1L).batchId(77L).debtorAccountId(1001L).batchId(78L); // fine, even twice

        assertThat(encoder.toString()).contains("batchId=78");
    }

    @Test
    void varDataBeforeTheGroupIsRefused() {
        assertThatThrownBy(() -> encoder.batchReference("SUPPLIERS-2026-01"))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageStartingWith("Illegal field access order. Cannot access field \"batchReference\" in state: V0_BLOCK.")
            .hasMessageContaining("Expected one of these transitions: [\"batchId(?)\", \"debtorAccountId(?)\"");
    }

    @Test
    void groupVarDataInTheWrongOrderIsRefused() {
        PaymentBatchEncoder.PaymentsEncoder payments = encoder.paymentsCount(1);
        payments.next().paymentId(1L).amountCents(100L);

        assertThatThrownBy(() -> payments.remittance("Invoice 1")) // creditorName comes first
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Cannot access field \"payments.remittance\" in state: V0_PAYMENTS_1_BLOCK");
    }

    @Test
    void aFixedFieldAfterVarDataIsRefused() {
        PaymentBatchEncoder.PaymentsEncoder payments = encoder.paymentsCount(1);
        payments.next().paymentId(1L).creditorName("Office Space BV");

        assertThatThrownBy(() -> payments.amountCents(100L)) // the element's block is behind us now
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Cannot access field \"payments.amountCents\"");
    }

    @Test
    void nextBeforeTheVarDataIsRefused() {
        PaymentBatchEncoder.PaymentsEncoder payments = encoder.paymentsCount(2);
        payments.next().paymentId(1L).amountCents(100L).creditorName("Office Space BV"); // remittance missing

        assertThatThrownBy(payments::next)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Cannot access next element in repeating group \"payments\"");
    }

    @Test
    void aMissingElementIsCaughtAtTheEnd() {
        PaymentBatchEncoder.PaymentsEncoder payments = encoder.paymentsCount(2);
        payments.next().paymentId(1L).amountCents(100L).creditorName("A").remittance("");
        // the second element is never written, and batchReference neither

        assertThatThrownBy(encoder::checkEncodingIsComplete)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageStartingWith("Not fully encoded, current state: V0_PAYMENTS_N_REMITTANCE_DONE");
    }

    @Test
    void theDomainCodecFollowsTheRules() {
        BatchCodec codec = new BatchCodec();

        codec.encode(SampleBatches.supplierRun(), buffer, 0); // calls checkEncodingIsComplete() itself

        assertThat(codec.decode(buffer, 0)).isEqualTo(SampleBatches.supplierRun());
    }
}
