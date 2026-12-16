package com.javanibble.module_02.section_03;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.module_02.support.SampleAuthorisations;
import com.javanibble.payments.AuthorisationCodec;
import com.javanibble.payments.sbe.CardAuthorisationDecoder;
import com.javanibble.payments.sbe.CardAuthorisationEncoder;
import com.javanibble.payments.sbe.MessageHeaderDecoder;
import com.javanibble.payments.sbe.MetaAttribute;

/**
 * Module 2.3 lab – constant fields live in the schema, not on the wire.
 * <ul>
 *   <li>{@code presence="constant"} gives the decoder a getter that returns the value from the schema.</li>
 *   <li>The encoder has no setter for it (only a getter), and the field takes zero bytes in the block.</li>
 *   <li>Constants work for numbers and for character arrays alike.</li>
 * </ul>
 * Use a constant for facts both sides agree on per schema, such as a channel or a protocol version.
 */
class ConstantFieldsTest {

    @Test
    void theDecoderReturnsTheSchemaValue() {
        UnsafeBuffer buffer = SampleAuthorisations.newBuffer();
        new AuthorisationCodec().encode(SampleAuthorisations.coffee(), buffer, 0);

        CardAuthorisationDecoder decoder =
            new CardAuthorisationDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());

        assertThat(decoder.channel()).isEqualTo("POS");
        assertThat(decoder.protocolVersion()).isEqualTo((short) 3);
    }

    @Test
    void evenAnEmptyBufferHasTheConstants() {
        // The getters never touch the buffer, so all-zero bytes make no difference.
        CardAuthorisationDecoder decoder = new CardAuthorisationDecoder()
            .wrap(SampleAuthorisations.newBuffer(), 0, CardAuthorisationDecoder.BLOCK_LENGTH, 0);

        assertThat(decoder.channel()).isEqualTo("POS");
        assertThat(decoder.channel(0)).isEqualTo((byte) 'P'); // character arrays also give byte access
    }

    @Test
    void constantsTakeNoSpace() {
        assertThat(CardAuthorisationEncoder.channelEncodingLength()).isZero();
        assertThat(CardAuthorisationEncoder.protocolVersionEncodingLength()).isZero();
        // Both sit "at" offset 80, the end of the 80-byte block.
        assertThat(CardAuthorisationEncoder.channelEncodingOffset()).isEqualTo(CardAuthorisationEncoder.BLOCK_LENGTH);
    }

    @Test
    void theEncoderHasNoSetter() {
        // A setter returns the encoder so calls can be chained; for a constant there is none.
        assertThat(settersOf(CardAuthorisationEncoder.class)).contains("merchantName", "amountMinor")
            .doesNotContain("channel", "protocolVersion");

        // The encoder can still read the constant, for symmetry with the decoder.
        assertThat(new CardAuthorisationEncoder().channel()).isEqualTo("POS");
    }

    @Test
    void thePresenceIsInTheMetadata() {
        assertThat(CardAuthorisationDecoder.channelMetaAttribute(MetaAttribute.PRESENCE)).isEqualTo("constant");
        assertThat(CardAuthorisationDecoder.cashbackMinorMetaAttribute(MetaAttribute.PRESENCE)).isEqualTo("optional");
        assertThat(CardAuthorisationDecoder.amountMinorMetaAttribute(MetaAttribute.PRESENCE)).isEqualTo("required");
    }

    private static List<String> settersOf(Class<?> type) {
        return Arrays.stream(type.getMethods())
            .filter(m -> m.getReturnType() == type && m.getParameterCount() > 0)
            .map(Method::getName)
            .distinct()
            .toList();
    }
}
