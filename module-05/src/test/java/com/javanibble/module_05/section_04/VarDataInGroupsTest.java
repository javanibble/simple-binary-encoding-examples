package com.javanibble.module_05.section_04;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

import org.agrona.ExpandableArrayBuffer;
import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.audit.AuditEvent;
import com.javanibble.audit.Result;
import com.javanibble.audit.sbe.AuditEventDecoder;
import com.javanibble.audit.sbe.AuditEventEncoder;
import com.javanibble.audit.sbe.MessageHeaderDecoder;
import com.javanibble.audit.sbe.MessageHeaderEncoder;
import com.javanibble.module_05.support.SampleEvents;

/**
 * Module 5.4 lab – var data inside groups, and the limits of a var data field.
 * <ul>
 *   <li>A group element can end with var data; read its fields, then its var data in order, then {@code next()}.</li>
 *   <li>The group's blockLength covers only the fixed part (here 0), so elements vary in size.</li>
 *   <li>The length type sets the maximum: a uint8 length refuses more than its maxValue (254).</li>
 *   <li>A fixed buffer that is too small fails mid-message; size it from the data or use a growing buffer.</li>
 * </ul>
 * Only the decoder can tell how long a message with var data is: walk it with {@code sbeDecodedLength()}.
 */
class VarDataInGroupsTest {

    private final ExpandableArrayBuffer buffer = SampleEvents.newBuffer();

    @Test
    void keyThenValueThenNext() {
        SampleEvents.codec().encode(SampleEvents.paymentApproved(), buffer, 0);
        AuditEventDecoder decoder = new AuditEventDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());

        List<String> pairs = new ArrayList<>();
        for (AuditEventDecoder.AttributesDecoder attribute : decoder.attributes()) {
            pairs.add(attribute.key() + "=" + attribute.value());
        }

        assertThat(pairs).containsExactly("paymentId=9001", "amount=€1.250,50");
        assertThat(decoder.actor()).isEqualTo("user:jane"); // after the group, the message's own var data
    }

    @Test
    void elementsWithOnlyVarDataHaveAnEmptyBlock() {
        SampleEvents.codec().encode(SampleEvents.paymentApproved(), buffer, 0);
        AuditEventDecoder decoder = new AuditEventDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());

        assertThat(decoder.attributes().actingBlockLength()).isZero();
        assertThat(AuditEventDecoder.AttributesDecoder.sbeBlockLength()).isZero();
    }

    @Test
    void aOneByteLengthHasALimit() {
        AuditEventEncoder encoder = new AuditEventEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder());
        encoder.attributesCount(0);

        assertThatThrownBy(() -> encoder.actor("u".repeat(255)))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("length > maxValue for type: 255");
        encoder.actor("u".repeat(254)); // the maximum fits
    }

    @Test
    void theDomainRefusesFirst() {
        assertThatThrownBy(() -> new AuditEvent(3L, Instant.EPOCH, Result.ERROR, "u".repeat(255), "x", new LinkedHashMap<>()))
            .hasMessage("actor must be 1 to 254 characters: 255");
    }

    @Test
    void aFixedBufferThatIsTooSmallFailsMidMessage() {
        UnsafeBuffer small = new UnsafeBuffer(new byte[64]);

        assertThatThrownBy(() -> SampleEvents.codec().encode(SampleEvents.paymentApproved(), small, 0))
            .isInstanceOf(IndexOutOfBoundsException.class);
        assertThat(small.getShort(2)).isEqualTo((short) 1); // the header was already written: half a message
    }

    @Test
    void walkTheMessageToKnowItsLength() {
        int written = SampleEvents.codec().encode(SampleEvents.paymentApproved(), buffer, 0);

        AuditEventDecoder decoder = new AuditEventDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());

        assertThat(MessageHeaderDecoder.ENCODED_LENGTH + decoder.sbeDecodedLength()).isEqualTo(written);
        assertThat(decoder.attributes().count()).isEqualTo(2); // sbeDecodedLength put the decoder back where it was
    }
}
