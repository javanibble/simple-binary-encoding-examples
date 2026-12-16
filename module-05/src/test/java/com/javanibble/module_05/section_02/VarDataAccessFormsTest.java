package com.javanibble.module_05.section_02;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;

import org.agrona.ExpandableArrayBuffer;
import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.javanibble.audit.sbe.AuditEventDecoder;
import com.javanibble.audit.sbe.MessageHeaderDecoder;
import com.javanibble.module_05.support.SampleEvents;

/**
 * Module 5.2 lab – five ways to read a var data field, from convenient to copy-free.
 * <ul>
 *   <li>{@code actor()} returns a new String: simple, but it allocates.</li>
 *   <li>{@code getActor(byte[], ...)} and {@code getActor(MutableDirectBuffer, ...)} copy into your storage.</li>
 *   <li>{@code getActor(Appendable)} (ASCII only) appends to a StringBuilder you reuse.</li>
 *   <li>{@code wrapActor(DirectBuffer)} copies nothing: it points a buffer at the bytes in the message.</li>
 *   <li>{@code actorLength()} peeks; {@code skipActor()} moves past without reading.</li>
 * </ul>
 * Every form except the length peek moves the decoder past the field – call exactly one of them per field.
 */
class VarDataAccessFormsTest {

    private final ExpandableArrayBuffer buffer = SampleEvents.newBuffer();
    private AuditEventDecoder decoder;

    @BeforeEach
    void positionAtTheActor() {
        SampleEvents.codec().encode(SampleEvents.paymentApproved(), buffer, 0); // actor is "user:jane"
        decoder = new AuditEventDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());
        decoder.attributes().forEach(attribute -> {
            attribute.skipKey();
            attribute.skipValue();
        });
    }

    @Test
    void asANewString() {
        assertThat(decoder.actor()).isEqualTo("user:jane");
    }

    @Test
    void intoAByteArray() {
        byte[] dst = new byte[32];

        int copied = decoder.getActor(dst, 0, dst.length);

        assertThat(copied).isEqualTo(9);
        assertThat(new String(dst, 0, copied, StandardCharsets.US_ASCII)).isEqualTo("user:jane");
    }

    @Test
    void aShortArrayTruncatesSilently() {
        byte[] dst = new byte[4];

        int copied = decoder.getActor(dst, 0, dst.length);

        assertThat(copied).isEqualTo(4);
        assertThat(new String(dst, StandardCharsets.US_ASCII)).isEqualTo("user");
        assertThat(decoder.action()).startsWith("Approved"); // and the decoder still moved past the whole field
    }

    @Test
    void intoAnotherBuffer() {
        UnsafeBuffer dst = new UnsafeBuffer(new byte[32]);

        int copied = decoder.getActor(dst, 10, 32 - 10);

        assertThat(dst.getStringWithoutLengthAscii(10, copied)).isEqualTo("user:jane");
    }

    @Test
    void appendToAReusedBuilder() {
        StringBuilder line = new StringBuilder("by ");

        decoder.getActor(line);

        assertThat(line).hasToString("by user:jane");
    }

    @Test
    void wrapWithoutCopying() {
        UnsafeBuffer view = new UnsafeBuffer(0, 0); // an empty view, reused for every message

        decoder.wrapActor(view);

        assertThat(view.capacity()).isEqualTo(9);
        assertThat(view.getStringWithoutLengthAscii(0, 9)).isEqualTo("user:jane");
        assertThat(view.byteArray()).isSameAs(buffer.byteArray()); // the message's own bytes
    }

    @Test
    void peekThenSkip() {
        assertThat(decoder.actorLength()).isEqualTo(9);
        assertThat(decoder.actorLength()).isEqualTo(9); // peeking does not move

        int skipped = decoder.skipActor();

        assertThat(skipped).isEqualTo(9);
        assertThat(decoder.action()).isEqualTo("Approved payment for café supplies");
    }
}
