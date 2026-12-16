package com.javanibble.module_06.section_03;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

import org.agrona.ExpandableArrayBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.identity.EventLog;
import com.javanibble.identity.IdentityEvent;
import com.javanibble.identity.IdentityEventCodec;
import com.javanibble.identity.sbe.LoginFailedDecoder;
import com.javanibble.identity.sbe.LoginSucceededDecoder;
import com.javanibble.identity.sbe.MessageHeaderDecoder;
import com.javanibble.identity.sbe.MessageHeaderEncoder;
import com.javanibble.module_06.support.SampleIdentityEvents;

/**
 * Module 6.3 lab – many messages in one buffer.
 * <ul>
 *   <li>An SBE message does not state its own total length; only decoding it tells you where it ends.</li>
 *   <li>Back to back without framing works only if the reader can decode every message type.</li>
 *   <li>A length prefix per message (a frame) lets a reader skip what it doesn't understand.</li>
 *   <li>Transports such as Aeron do this framing for you; for files and sockets you add it yourself.</li>
 * </ul>
 * Frame every message you store or send, unless the transport already does.
 */
class StreamsOfMessagesTest {

    private final ExpandableArrayBuffer buffer = SampleIdentityEvents.newBuffer();
    private final IdentityEventCodec codec = new IdentityEventCodec();

    @Test
    void backToBackWithoutFraming() {
        int offset = 0;
        for (IdentityEvent event : SampleIdentityEvents.session()) {
            offset += codec.encode(event, buffer, offset); // the next message starts where this one ends
        }

        assertThat(offset).isEqualTo(22 + 37 + 38 + 24);
    }

    @Test
    void walkingAnUnframedStreamNeedsEveryDecoder() {
        int end = codec.encode(SampleIdentityEvents.wrongPassword(), buffer, 0);
        codec.encode(SampleIdentityEvents.login(), buffer, end);

        // To find the second message we must decode the first one – fully, var data included.
        MessageHeaderDecoder header = new MessageHeaderDecoder().wrap(buffer, 0);
        LoginFailedDecoder first = new LoginFailedDecoder().wrapAndApplyHeader(buffer, 0, header);
        int second = MessageHeaderDecoder.ENCODED_LENGTH + first.sbeDecodedLength();

        assertThat(second).isEqualTo(22);
        assertThat(new LoginSucceededDecoder().wrapAndApplyHeader(buffer, second, header).username()).isEqualTo("jane");
    }

    @Test
    void framesStartWithTheirLength() {
        EventLog log = new EventLog();

        int frame = log.append(SampleIdentityEvents.wrongPassword());

        assertThat(frame).isEqualTo(4 + 22);
        assertThat(log.buffer().getInt(0, ByteOrder.LITTLE_ENDIAN)).isEqualTo(22);
        assertThat(new MessageHeaderDecoder().wrap(log.buffer(), 4).templateId()).isEqualTo(2);
    }

    @Test
    void readTheLogBack() {
        EventLog log = new EventLog();
        SampleIdentityEvents.session().forEach(log::append);

        List<IdentityEvent> read = new ArrayList<>();
        EventLog.ReadSummary summary = log.readAll(read::add);

        assertThat(read).containsExactlyElementsOf(SampleIdentityEvents.session());
        assertThat(summary).isEqualTo(new EventLog.ReadSummary(4, 0));
        assertThat(log.size()).isEqualTo(4 * 4 + 121);
    }

    @Test
    void anUnknownMessageIsSkippedNotFatal() {
        ExpandableArrayBuffer future = new ExpandableArrayBuffer(64);
        new MessageHeaderEncoder().wrap(future, 0).templateId(5).schemaId(106).blockLength(12).version(1);
        // ...plus 12 bytes of a message type this reader has never seen

        EventLog log = new EventLog();
        log.append(SampleIdentityEvents.login());
        log.appendRaw(future, 0, 8 + 12);
        log.append(SampleIdentityEvents.logout());

        List<IdentityEvent> read = new ArrayList<>();
        EventLog.ReadSummary summary = log.readAll(read::add);

        assertThat(summary).isEqualTo(new EventLog.ReadSummary(2, 1));
        assertThat(read).containsExactly(SampleIdentityEvents.login(), SampleIdentityEvents.logout());
    }
}
