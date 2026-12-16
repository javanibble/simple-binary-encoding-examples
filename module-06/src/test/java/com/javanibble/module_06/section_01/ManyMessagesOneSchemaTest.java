package com.javanibble.module_06.section_01;

import static org.assertj.core.api.Assertions.assertThat;

import org.agrona.ExpandableArrayBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.identity.IdentityEvent;
import com.javanibble.identity.IdentityEventCodec;
import com.javanibble.identity.sbe.LoginFailedEncoder;
import com.javanibble.identity.sbe.LoginSucceededEncoder;
import com.javanibble.identity.sbe.MessageHeaderDecoder;
import com.javanibble.identity.sbe.MessageHeaderEncoder;
import com.javanibble.identity.sbe.SessionEndedEncoder;
import com.javanibble.identity.sbe.TokenIssuedEncoder;
import com.javanibble.module_06.support.SampleIdentityEvents;

/**
 * Module 6.1 lab – one schema, several messages.
 * <ul>
 *   <li>Each {@code <sbe:message>} gets its own encoder and decoder; its {@code id} becomes TEMPLATE_ID.</li>
 *   <li>All messages share the schema id, the version, the header and the types.</li>
 *   <li>Field ids only need to be unique within one message.</li>
 *   <li>One header encoder can serve every message encoder.</li>
 * </ul>
 * Group messages into one schema when they evolve together and travel on the same stream.
 */
class ManyMessagesOneSchemaTest {

    private final ExpandableArrayBuffer buffer = SampleIdentityEvents.newBuffer();

    @Test
    void eachMessageHasATemplateId() {
        assertThat(LoginSucceededEncoder.TEMPLATE_ID).isEqualTo(1);
        assertThat(LoginFailedEncoder.TEMPLATE_ID).isEqualTo(2);
        assertThat(TokenIssuedEncoder.TEMPLATE_ID).isEqualTo(3);
        assertThat(SessionEndedEncoder.TEMPLATE_ID).isEqualTo(4);
    }

    @Test
    void theyShareTheSchema() {
        assertThat(LoginSucceededEncoder.SCHEMA_ID)
            .isEqualTo(SessionEndedEncoder.SCHEMA_ID)
            .isEqualTo(MessageHeaderEncoder.SCHEMA_ID)
            .isEqualTo(106);
    }

    @Test
    void fieldIdsAreScopedToTheirMessage() {
        // Both messages have a field with id 1, and that is fine.
        assertThat(LoginSucceededEncoder.userIdId()).isEqualTo(1);
        assertThat(SessionEndedEncoder.sessionIdId()).isEqualTo(1);
    }

    @Test
    void eachMessageHasItsOwnBlock() {
        assertThat(LoginFailedEncoder.BLOCK_LENGTH).isEqualTo(9);     // int64 + uint8 enum
        assertThat(SessionEndedEncoder.BLOCK_LENGTH).isEqualTo(16);   // two int64
        assertThat(TokenIssuedEncoder.BLOCK_LENGTH).isEqualTo(21);    // 8 + 8 + 4 + 1
    }

    @Test
    void oneHeaderEncoderForAll() {
        MessageHeaderEncoder header = new MessageHeaderEncoder();

        new LoginSucceededEncoder().wrapAndApplyHeader(buffer, 0, header);
        new SessionEndedEncoder().wrapAndApplyHeader(buffer, 100, header); // the same header flyweight, re-wrapped

        assertThat(new MessageHeaderDecoder().wrap(buffer, 0).templateId()).isEqualTo(1);
        assertThat(new MessageHeaderDecoder().wrap(buffer, 100).templateId()).isEqualTo(4);
    }

    @Test
    void theDomainCodecHandlesEveryEvent() {
        IdentityEventCodec codec = new IdentityEventCodec();

        for (IdentityEvent event : SampleIdentityEvents.session()) {
            codec.encode(event, buffer, 0);
            assertThat(codec.decode(buffer, 0)).isEqualTo(event);
        }
    }
}
