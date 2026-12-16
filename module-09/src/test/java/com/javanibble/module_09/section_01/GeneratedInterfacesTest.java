package com.javanibble.module_09.section_01;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.agrona.ExpandableArrayBuffer;
import org.agrona.sbe.CompositeDecoderFlyweight;
import org.agrona.sbe.MessageDecoderFlyweight;
import org.agrona.sbe.MessageEncoderFlyweight;
import org.junit.jupiter.api.Test;

import com.javanibble.module_09.support.SampleTokens;
import com.javanibble.oauth.MessageRouter;
import com.javanibble.oauth.TokenDtoMapper;
import com.javanibble.oauth.sbe.AccessTokenIssuedDecoder;
import com.javanibble.oauth.sbe.AccessTokenIssuedEncoder;
import com.javanibble.oauth.sbe.RevocationReason;
import com.javanibble.oauth.sbe.TokenRevokedDecoder;
import com.javanibble.oauth.sbe.TokenRevokedEncoder;
import com.javanibble.oauth.sbe.common.MessageHeaderDecoder;
import com.javanibble.oauth.sbe.common.MessageHeaderEncoder;

/**
 * Module 9.1 lab – {@code sbe.java.generate.interfaces=true}.
 * <ul>
 *   <li>Message codecs implement Agrona's {@code MessageEncoderFlyweight}/{@code MessageDecoderFlyweight};
 *       composites implement {@code CompositeEncoderFlyweight}/{@code CompositeDecoderFlyweight}.</li>
 *   <li>The interfaces cover what every message has: ids, block length, wrap, limit, appendTo.</li>
 *   <li>That is enough for generic code – a router, a logger, a recorder – that never names a message type.</li>
 * </ul>
 * Without the option the codecs implement nothing (compare Module 1), and generic code needs reflection.
 */
class GeneratedInterfacesTest {

    private final ExpandableArrayBuffer buffer = SampleTokens.newBuffer();

    @Test
    void codecsImplementAgronaInterfaces() {
        assertThat(new AccessTokenIssuedEncoder()).isInstanceOf(MessageEncoderFlyweight.class);
        assertThat(new TokenRevokedDecoder()).isInstanceOf(MessageDecoderFlyweight.class);
        assertThat(new MessageHeaderDecoder()).isInstanceOf(CompositeDecoderFlyweight.class);
    }

    @Test
    void genericCodeReadsTheIds() {
        MessageEncoderFlyweight[] encoders = {new AccessTokenIssuedEncoder(), new TokenRevokedEncoder()};

        assertThat(encoders).extracting(MessageEncoderFlyweight::sbeTemplateId).containsExactly(1, 2);
        assertThat(encoders).extracting(MessageEncoderFlyweight::sbeSchemaId).containsOnly(109);
    }

    @Test
    void theRouterPicksTheDecoder() {
        new TokenDtoMapper().encode(SampleTokens.mobileApp(), buffer, 0);
        new TokenRevokedEncoder().wrapAndApplyHeader(buffer, 200, new MessageHeaderEncoder())
            .tokenId(9001L).revokedAtEpochMillis(1L).reason(RevocationReason.USER_LOGOUT);
        MessageRouter router = new MessageRouter(109)
            .register(new AccessTokenIssuedDecoder())
            .register(new TokenRevokedDecoder());

        MessageDecoderFlyweight first = router.route(buffer, 0);
        MessageDecoderFlyweight second = router.route(buffer, 200);

        assertThat(first).isInstanceOf(AccessTokenIssuedDecoder.class);
        assertThat(((TokenRevokedDecoder) second).reason()).isEqualTo(RevocationReason.USER_LOGOUT);
    }

    @Test
    void theRouterDescribesAnyMessage() {
        new TokenRevokedEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder())
            .tokenId(9001L).revokedAtEpochMillis(1L).reason(RevocationReason.CONSENT_REVOKED);
        MessageRouter router = new MessageRouter(109).register(new TokenRevokedDecoder());

        assertThat(router.describe(buffer, 0)).startsWith("[TokenRevoked]").endsWith("reason=CONSENT_REVOKED");
    }

    @Test
    void theRouterRefusesWhatItDoesNotKnow() {
        new TokenRevokedEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder());
        MessageRouter router = new MessageRouter(109).register(new AccessTokenIssuedDecoder());

        assertThatThrownBy(() -> router.route(buffer, 0)).hasMessage("no decoder for schemaId=109, templateId=2");
    }

    @Test
    void decodedLengthWorksThroughTheInterface() {
        int written = new TokenDtoMapper().encode(SampleTokens.mobileApp(), buffer, 0);
        MessageDecoderFlyweight decoder = new MessageRouter(109).register(new AccessTokenIssuedDecoder()).route(buffer, 0);

        // sbeDecodedLength() is a default method on the interface: it walks groups and var data.
        assertThat(MessageHeaderDecoder.ENCODED_LENGTH + decoder.sbeDecodedLength()).isEqualTo(written);
    }
}
