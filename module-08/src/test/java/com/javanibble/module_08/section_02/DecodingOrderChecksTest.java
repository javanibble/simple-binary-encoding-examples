package com.javanibble.module_08.section_02;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.agrona.ExpandableArrayBuffer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.javanibble.batch.BatchCodec;
import com.javanibble.batch.sbe.MessageHeaderDecoder;
import com.javanibble.batch.sbe.PaymentBatchDecoder;
import com.javanibble.module_08.support.SampleBatches;

/**
 * Module 8.2 lab – the decoder refuses to read out of order.
 * <ul>
 *   <li>Every silent misread from Modules 4 and 5 – var data too early, a skipped group, a skipped var data
 *       field – now throws at the call that would have read the wrong bytes.</li>
 *   <li>To move on without reading, say so: {@code skipXxx()} for var data, {@code sbeSkip()} for an element.</li>
 *   <li>{@code sbeRewind()} resets the state as well as the position.</li>
 * </ul>
 * Reading in schema order is not a style choice: it is the only order in which the bytes make sense.
 */
class DecodingOrderChecksTest {

    private final ExpandableArrayBuffer buffer = SampleBatches.newBuffer();
    private PaymentBatchDecoder decoder;

    @BeforeEach
    void encodeTheSampleBatch() {
        new BatchCodec().encode(SampleBatches.supplierRun(), buffer, 0);
        decoder = new PaymentBatchDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());
    }

    @Test
    void varDataBeforeTheGroupIsRefused() {
        assertThatThrownBy(decoder::batchReference)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Cannot access field \"batchReference\" in state: V0_BLOCK");
    }

    @Test
    void anElementsVarDataMustBeVisitedBeforeNext() {
        PaymentBatchDecoder.PaymentsDecoder payments = decoder.payments();
        payments.next().amountCents();

        assertThatThrownBy(payments::next) // the unchecked codecs of Module 4.2 misread silently here
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Cannot access next element in repeating group \"payments\"");
    }

    @Test
    void skippingIsAnExplicitVisit() {
        PaymentBatchDecoder.PaymentsDecoder payments = decoder.payments();
        payments.next();
        payments.skipCreditorName();
        payments.skipRemittance();

        assertThat(payments.next().paymentId()).isEqualTo(2L);
    }

    @Test
    void sbeSkipPassesAWholeElement() {
        PaymentBatchDecoder.PaymentsDecoder payments = decoder.payments();

        payments.next().sbeSkip();

        assertThat(payments.next().creditorName()).isEqualTo("Cloud Hosting Ltd");
    }

    @Test
    void fixedFieldsAfterVarDataAreRefused() {
        PaymentBatchDecoder.PaymentsDecoder payment = decoder.payments().next();
        payment.creditorName();

        // Without checks this read worked (Module 4.2); the generated state machine is stricter than the format.
        assertThatThrownBy(payment::amountCents)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Cannot access field \"payments.amountCents\"");
    }

    @Test
    void sbeRewindStartsOver() {
        decoder.payments().forEach(PaymentBatchDecoder.PaymentsDecoder::sbeSkip);
        decoder.batchReference();

        decoder.sbeRewind();

        assertThat(decoder.payments().count()).isEqualTo(3);
    }

    @Test
    void theDomainCodecSkipsExplicitly() {
        assertThat(new BatchCodec().totalCents(buffer, 0)).isEqualTo(178_000L);
    }
}
