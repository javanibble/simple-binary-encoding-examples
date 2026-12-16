package com.javanibble.module_06.section_02;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.agrona.ExpandableArrayBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.identity.IdentityEvent;
import com.javanibble.identity.IdentityEventCodec;
import com.javanibble.identity.LoginFailed;
import com.javanibble.identity.LoginSucceeded;
import com.javanibble.identity.SessionEnded;
import com.javanibble.identity.TokenIssued;
import com.javanibble.identity.UnknownMessageException;
import com.javanibble.identity.sbe.LoginSucceededDecoder;
import com.javanibble.identity.sbe.MessageHeaderDecoder;
import com.javanibble.identity.sbe.MessageHeaderEncoder;
import com.javanibble.module_06.support.SampleIdentityEvents;

/**
 * Module 6.2 lab – read the header, then pick the decoder.
 * <ul>
 *   <li>The header is the only part that every message has; decode it first, with no assumption.</li>
 *   <li>Switch on the template id; TEMPLATE_ID constants are compile-time constants, so they work as case labels.</li>
 *   <li>Check the schema id as well: another schema may reuse the same template ids.</li>
 *   <li>A sealed domain type makes the other direction (encoding) complete at compile time.</li>
 * </ul>
 * Decide up front what an unknown message means for you: an error here, a skip in Module 6.3.
 */
class DispatchingTest {

    private final ExpandableArrayBuffer buffer = SampleIdentityEvents.newBuffer();
    private final IdentityEventCodec codec = new IdentityEventCodec();

    @Test
    void theHeaderSaysWhatFollows() {
        codec.encode(SampleIdentityEvents.token(), buffer, 0);

        MessageHeaderDecoder header = new MessageHeaderDecoder().wrap(buffer, 0);

        assertThat(header.templateId()).isEqualTo(3);
        assertThat(header.blockLength()).isEqualTo(21);
    }

    @Test
    void decodeReturnsTheRightType() {
        codec.encode(SampleIdentityEvents.wrongPassword(), buffer, 0);
        codec.encode(SampleIdentityEvents.logout(), buffer, 100);

        assertThat(codec.decode(buffer, 0)).isInstanceOf(LoginFailed.class);
        assertThat(codec.decode(buffer, 100)).isInstanceOf(SessionEnded.class);
    }

    @Test
    void patternMatchOnTheResult() {
        codec.encode(SampleIdentityEvents.token(), buffer, 0);

        IdentityEvent event = codec.decode(buffer, 0);
        String summary = switch (event) {   // no default needed: IdentityEvent is sealed
            case LoginSucceeded e -> "login " + e.username();
            case LoginFailed e -> "failed " + e.reason();
            case TokenIssued e -> "token until " + e.expiresAt();
            case SessionEnded e -> "logout " + e.sessionId();
        };

        assertThat(summary).isEqualTo("token until 2026-01-15T09:45:06Z");
    }

    @Test
    void anUnknownTemplateIdIsRefused() {
        new MessageHeaderEncoder().wrap(buffer, 0).templateId(5).schemaId(106).blockLength(0).version(0);

        assertThatThrownBy(() -> codec.decode(buffer, 0))
            .isInstanceOf(UnknownMessageException.class)
            .hasMessage("Unknown message: schemaId=106, templateId=5");
    }

    @Test
    void anotherSchemaIsRefusedEvenWithAKnownTemplateId() {
        codec.encode(SampleIdentityEvents.login(), buffer, 0);
        new MessageHeaderEncoder().wrap(buffer, 0).schemaId(105); // template id 1 is also used by schema 105

        assertThatThrownBy(() -> codec.decode(buffer, 0))
            .isInstanceOf(UnknownMessageException.class)
            .extracting("schemaId", "templateId")
            .containsExactly(105, 1);
    }

    @Test
    void theGeneratedDecoderChecksOnlyTheTemplateId() {
        codec.encode(SampleIdentityEvents.login(), buffer, 0);
        new MessageHeaderEncoder().wrap(buffer, 0).schemaId(105);

        // Without the codec's own check, a foreign message would be decoded as if it were ours.
        LoginSucceededDecoder decoder = new LoginSucceededDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());
        assertThat(decoder.userId()).isEqualTo(1001L);
    }
}
