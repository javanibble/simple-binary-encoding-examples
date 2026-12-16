package com.javanibble.module_08.section_04;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.agrona.ExpandableArrayBuffer;
import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.batch.BatchCodec;
import com.javanibble.batch.BatchPayment;
import com.javanibble.batch.PaymentBatch;
import com.javanibble.batch.sbe.MessageHeaderDecoder;
import com.javanibble.batch.sbe.MessageHeaderEncoder;
import com.javanibble.batch.sbe.PaymentBatchDecoder;
import com.javanibble.batch.sbe.PaymentBatchEncoder;
import com.javanibble.module_08.support.SampleBatches;

/**
 * Module 8.4 lab – mistakes that precedence checks do NOT catch, and one they do.
 * <ul>
 *   <li>A group decoder is one object, moved along: collecting it in a list collects the same object N times.</li>
 *   <li>A wrapped view ({@code wrapXxx}) is only valid while the message bytes are; overwrite them and it changes.</li>
 *   <li>Re-wrapping a codec starts a new message: state and position both reset.</li>
 *   <li>The checks are on because Agrona's bounds checks are on; {@code -Dsbe.enable.precedence.checks=false}
 *       or {@code -Dagrona.disable.bounds.checks=true} turns them off for the whole JVM.</li>
 * </ul>
 * Copy values out of a flyweight before you keep them; keep flyweights themselves only as reusable cursors.
 */
class FlyweightPitfallsTest {

    private final ExpandableArrayBuffer buffer = SampleBatches.newBuffer();

    private PaymentBatchDecoder decoder() {
        return new PaymentBatchDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());
    }

    @Test
    void collectingTheGroupFlyweightCollectsOneObject() {
        new BatchCodec().encode(SampleBatches.supplierRun(), buffer, 0);

        List<PaymentBatchDecoder.PaymentsDecoder> kept = new ArrayList<>();
        for (PaymentBatchDecoder.PaymentsDecoder payment : decoder().payments()) {
            kept.add(payment); // the same instance every time
            payment.sbeSkip();
        }

        assertThat(kept).hasSize(3);
        assertThat(kept.stream().distinct()).hasSize(1); // a flyweight has no equals(): distinct means "not the same object"
    }

    @Test
    void copyValuesOutInstead() {
        new BatchCodec().encode(SampleBatches.supplierRun(), buffer, 0);

        List<Long> ids = new ArrayList<>();
        for (PaymentBatchDecoder.PaymentsDecoder payment : decoder().payments()) {
            ids.add(payment.paymentId());
            payment.skipCreditorName();
            payment.skipRemittance();
        }

        assertThat(ids).containsExactly(1L, 2L, 3L);
    }

    @Test
    void aWrappedViewFollowsTheBuffer() {
        BatchCodec codec = new BatchCodec();
        codec.encode(SampleBatches.supplierRun(), buffer, 0);
        UnsafeBuffer name = new UnsafeBuffer(0, 0);
        decoder().payments().next().wrapCreditorName(name);
        String copied = name.getStringWithoutLengthAscii(0, name.capacity());

        codec.encode(new PaymentBatch(78L, 1001L, Instant.EPOCH,
            List.of(new BatchPayment(1L, 5L, "Other Supplier!", "")), "X"), buffer, 0); // the buffer is reused

        assertThat(copied).isEqualTo("Office Space BV");
        assertThat(name.getStringWithoutLengthAscii(0, name.capacity())).isEqualTo("Other Supplier!"); // changed
    }

    @Test
    void reWrappingStartsANewMessage() {
        PaymentBatchEncoder encoder = new PaymentBatchEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder());
        encoder.batchId(1L).paymentsCount(1).next().paymentId(1L); // half a message...

        encoder.wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder()); // ...abandoned

        assertThat(encoder.batchId(2L).encodedLength()).isEqualTo(PaymentBatchEncoder.BLOCK_LENGTH);
    }

    @Test
    void anUnwrappedCodecIsRefused() {
        assertThatThrownBy(() -> new PaymentBatchDecoder().batchId())
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("in state: NOT_WRAPPED");
    }

    @Test
    void theChecksAreOnInThisJvm() throws ReflectiveOperationException {
        Field flag = PaymentBatchEncoder.class.getDeclaredField("SBE_ENABLE_PRECEDENCE_CHECKS");
        flag.setAccessible(true);

        assertThat(flag.getBoolean(null)).isTrue();
        assertThat(System.getProperty("agrona.disable.bounds.checks")).isNull(); // the default the flag follows
    }
}
