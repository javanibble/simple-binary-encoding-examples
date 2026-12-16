package com.javanibble.module_05.section_01;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;

import org.agrona.ExpandableArrayBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.audit.AuditEvent;
import com.javanibble.audit.sbe.AuditEventDecoder;
import com.javanibble.audit.sbe.AuditEventEncoder;
import com.javanibble.audit.sbe.MessageHeaderDecoder;
import com.javanibble.audit.sbe.MessageHeaderEncoder;
import com.javanibble.module_05.support.SampleEvents;

/**
 * Module 5.1 lab – variable-length strings: a length, then the bytes.
 * <ul>
 *   <li>{@code <data>} fields come after the block and the groups; each one starts with its length.</li>
 *   <li>The length counts bytes, not characters: UTF-8 text can be longer on the wire than {@code length()}.</li>
 *   <li>Var data has no offset of its own: the codec writes and reads it at the current position.</li>
 *   <li>So they must be written, and read, in schema order – reading one too early reads another field.</li>
 * </ul>
 * An empty string and null both encode as length 0 and decode as "".
 */
class VarStringsTest {

    private final ExpandableArrayBuffer buffer = SampleEvents.newBuffer();
    private final AuditEventEncoder encoder =
        new AuditEventEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder());

    private AuditEventDecoder decoder() {
        return new AuditEventDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());
    }

    @Test
    void writeAndReadInOrder() {
        encoder.eventId(1L).attributesCount(0);
        encoder.actor("user:jane").action("Viewed account 1001");

        AuditEventDecoder decoder = decoder();
        decoder.attributes(); // the group comes first, even when empty

        assertThat(decoder.actor()).isEqualTo("user:jane");
        assertThat(decoder.action()).isEqualTo("Viewed account 1001");
    }

    @Test
    void theLengthComesFirst() {
        encoder.attributesCount(0);
        encoder.actor("user:jane");

        int actorStart = MessageHeaderEncoder.ENCODED_LENGTH + AuditEventEncoder.BLOCK_LENGTH + 4; // after the group header
        assertThat(buffer.getByte(actorStart)).isEqualTo((byte) 9); // a uint8 length...
        assertThat(buffer.getStringWithoutLengthAscii(actorStart + 1, 9)).isEqualTo("user:jane"); // ...then the bytes
        assertThat(AuditEventEncoder.actorHeaderLength()).isEqualTo(1);
        assertThat(AuditEventEncoder.actionHeaderLength()).isEqualTo(4); // varStringEncoding uses a uint32
    }

    @Test
    void utf8LengthIsInBytes() {
        String action = "Approved payment for café supplies"; // é is 2 bytes in UTF-8
        encoder.attributesCount(0);
        encoder.actor("user:jane").action(action);

        AuditEventDecoder decoder = decoder();
        decoder.attributes();
        decoder.skipActor();

        assertThat(decoder.actionLength()).isEqualTo(action.getBytes(StandardCharsets.UTF_8).length).isEqualTo(35);
        assertThat(action).hasSize(34);
        assertThat(decoder.action()).isEqualTo(action);
    }

    @Test
    void readingOutOfOrderReturnsTheWrongField() {
        encoder.attributesCount(0);
        encoder.actor("user:jane").action("Viewed account 1001");

        AuditEventDecoder decoder = decoder();
        decoder.attributes();

        // action() reads "the next var data" – actor's bytes – with action's 4-byte length header:
        // 09 75 73 65 (the length 9, then "use") becomes a length of 1,702,065,417 bytes.
        assertThatThrownBy(decoder::action)
            .isInstanceOf(IndexOutOfBoundsException.class)
            .hasMessageContaining("1702065417");
    }

    @Test
    void emptyAndNullAreTheSame() {
        encoder.attributesCount(0);
        encoder.actor("").action(null);

        AuditEventDecoder decoder = decoder();
        decoder.attributes();

        assertThat(decoder.actor()).isEmpty();
        assertThat(decoder.action()).isEmpty();
    }

    @Test
    void theBlockStaysTheSameSize() {
        int shortEvent = SampleEvents.codec().encode(SampleEvents.loginDenied(), buffer, 0);
        int longEvent = SampleEvents.codec().encode(SampleEvents.paymentApproved(), buffer, 0);

        // Var data grows the message, never the block: fixed fields keep their offsets.
        assertThat(AuditEventEncoder.BLOCK_LENGTH).isEqualTo(17);
        assertThat(longEvent).isGreaterThan(shortEvent);
    }

    @Test
    void theDomainCodecRoundTrips() {
        AuditEvent event = SampleEvents.paymentApproved();

        SampleEvents.codec().encode(event, buffer, 0);

        assertThat(SampleEvents.codec().decode(buffer, 0)).isEqualTo(event);
    }
}
